package com.partitura.violao

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {

    companion object {
        private const val REQ_RECORD_AUDIO = 2001
    }

    private lateinit var colors: ThemeColors
    private lateinit var repo: ScoreRepository
    private lateinit var progress: ProgressStore
    private val synth = PolyphonicGuitarSynth()

    private var pitchEngine: AudioPitchEngine? = null
    private var activeOnPitch: ((Float, Float, Boolean) -> Unit)? = null
    private var activeOnSilence: (() -> Unit)? = null
    private var pendingMicGrant: (() -> Unit)? = null

    private lateinit var rootFrame: FrameLayout
    private lateinit var tabHost: FrameLayout
    private lateinit var overlayHost: FrameLayout

    private lateinit var roadmapTab: RoadmapTabView
    private lateinit var drillTab: DrillTabView
    private lateinit var repertoireTab: RepertoireTabView
    private lateinit var theoryTab: TheoryLabTabView

    private val navItems = ArrayList<Pair<LinearLayout, TextView>>(4)
    private var currentTab = 0
    private var activeStudio: ScoreStudioView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        colors = ThemeColors(this)
        repo = ScoreRepository(this)
        progress = ProgressStore(this)
        configureSystemBars()

        pitchEngine = AudioPitchEngine(
            onPitch = { f, r, o -> activeOnPitch?.invoke(f, r, o) },
            onSilence = { activeOnSilence?.invoke() },
            onError = {}
        )

        buildUi()
        switchTab(0)
    }

    override fun onPause() {
        super.onPause()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        pitchEngine?.stop()
        drillTab.onTabHidden()
        theoryTab.onTabHidden()
        activeStudio?.cleanup()
        synth.release()
    }

    override fun onDestroy() {
        super.onDestroy()
        pitchEngine?.stop()
        activeStudio?.cleanup()
        synth.release()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (overlayHost.childCount > 0) {
            closeOverlay()
            return
        }
        if (currentTab != 0) {
            switchTab(0)
            return
        }
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_RECORD_AUDIO &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            val cb = pendingMicGrant
            pendingMicGrant = null
            cb?.invoke()
        } else {
            pendingMicGrant = null
        }
    }

    private fun hasMicPermission(): Boolean {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestMicPermission(onGranted: () -> Unit) {
        if (hasMicPermission()) {
            onGranted()
        } else {
            pendingMicGrant = onGranted
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_RECORD_AUDIO)
        }
    }

    private fun isNightMode(): Boolean {
        val mask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mask == Configuration.UI_MODE_NIGHT_YES
    }

    private fun configureSystemBars() {
        window.statusBarColor = colors.bg
        window.navigationBarColor = colors.bg
        val lightBars = !isNightMode()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.decorView.post {
                val controller = window.insetsController ?: return@post
                val flags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                controller.setSystemBarsAppearance(if (lightBars) flags else 0, flags)
            }
        } else {
            @Suppress("DEPRECATION")
            var vis = window.decorView.systemUiVisibility
            @Suppress("DEPRECATION")
            vis = if (lightBars) {
                vis or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0)
            } else {
                vis and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv() and
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv() else -1)
            }
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = vis
        }
    }

    private fun buildUi() {
        rootFrame = FrameLayout(this).apply {
            setBackgroundColor(colors.bg)
        }

        val mainCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        mainCol.setOnApplyWindowInsetsListener { v, insets ->
            val top = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                insets.getInsets(android.view.WindowInsets.Type.systemBars()).top
            } else {
                @Suppress("DEPRECATION") insets.systemWindowInsetTop
            }
            val bot = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                insets.getInsets(android.view.WindowInsets.Type.systemBars()).bottom
            } else {
                @Suppress("DEPRECATION") insets.systemWindowInsetBottom
            }
            v.setPadding(0, top, 0, bot)
            overlayHost.setPadding(0, top, 0, bot)
            insets
        }

        tabHost = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }

        roadmapTab = RoadmapTabView(this, progress) { lesson -> openLessonSheet(lesson) }
        drillTab = DrillTabView(
            context = this,
            synth = synth,
            progress = progress,
            hasMicPermission = { hasMicPermission() },
            requestMicPermission = { cb -> requestMicPermission(cb) },
            registerMicCallbacks = { p, s -> activeOnPitch = p; activeOnSilence = s },
            startMicEngine = {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                pitchEngine?.start()
            },
            stopMicEngine = {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                pitchEngine?.stop()
            }
        )
        repertoireTab = RepertoireTabView(this, repo, progress) { summary ->
            openScoreStudio(summary.id)
        }
        theoryTab = TheoryLabTabView(this, synth) { openLicensesSheet() }

        tabHost.addView(roadmapTab, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        tabHost.addView(drillTab, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        tabHost.addView(repertoireTab, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        tabHost.addView(theoryTab, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        // Minimal Apple-style Bottom Navigation Bar
        val divider = View(this).apply {
            setBackgroundColor(colors.border)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(this@MainActivity, 1))
        }
        val navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(colors.bg)
            setPadding(UiKit.dp(this@MainActivity, 8), UiKit.dp(this@MainActivity, 6), UiKit.dp(this@MainActivity, 8), UiKit.dp(this@MainActivity, 8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val tabs = listOf("Trilha", "Treino", "Repertório", "Teoria")
        for (i in tabs.indices) {
            val tv = UiKit.makeText(this, tabs[i], 13f, colors.muted, medium = true, gravity = Gravity.CENTER)
            val pill = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(UiKit.dp(this@MainActivity, 6), UiKit.dp(this@MainActivity, 9), UiKit.dp(this@MainActivity, 6), UiKit.dp(this@MainActivity, 9))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = UiKit.dp(this@MainActivity, 2)
                    marginEnd = UiKit.dp(this@MainActivity, 2)
                }
                addView(tv)
                setOnClickListener { switchTab(i) }
            }
            navItems.add(pill to tv)
            navBar.addView(pill)
        }

        mainCol.addView(tabHost)
        mainCol.addView(divider)
        mainCol.addView(navBar)

        overlayHost = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        rootFrame.addView(mainCol)
        rootFrame.addView(overlayHost)
        setContentView(rootFrame)
    }

    private fun switchTab(idx: Int) {
        if (idx != 1) drillTab.onTabHidden()
        if (idx != 3) theoryTab.onTabHidden()
        currentTab = idx

        roadmapTab.visibility = if (idx == 0) View.VISIBLE else View.GONE
        drillTab.visibility = if (idx == 1) View.VISIBLE else View.GONE
        repertoireTab.visibility = if (idx == 2) View.VISIBLE else View.GONE
        theoryTab.visibility = if (idx == 3) View.VISIBLE else View.GONE

        if (idx == 0) roadmapTab.refresh()
        if (idx == 1) drillTab.onTabVisible()
        if (idx == 2) repertoireTab.refresh()

        for (i in navItems.indices) {
            val (pill, tv) = navItems[i]
            if (i == idx) {
                pill.background = UiKit.pillDrawable(this, colors.surfaceActive, Color.TRANSPARENT)
                tv.setTextColor(colors.text)
            } else {
                pill.background = null
                tv.setTextColor(colors.muted)
            }
        }
    }

    private fun openScoreStudio(scoreId: String) {
        drillTab.onTabHidden()
        theoryTab.onTabHidden()
        closeOverlay()
        val sc = try {
            repo.loadScore(scoreId)
        } catch (_: Throwable) {
            return
        }
        val studio = ScoreStudioView(
            context = this,
            score = sc,
            synth = synth,
            progress = progress,
            requestMicPermission = { cb -> requestMicPermission(cb) },
            registerMicCallbacks = { p, s -> activeOnPitch = p; activeOnSilence = s },
            startMicEngine = {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                pitchEngine?.start()
            },
            stopMicEngine = {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                pitchEngine?.stop()
            },
            onClose = {
                closeOverlay()
                repertoireTab.refresh()
                roadmapTab.refresh()
            }
        )
        activeStudio = studio
        overlayHost.addView(studio, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
    }

    private fun openLessonSheet(lesson: CurriculumData.LessonDef) {
        drillTab.onTabHidden()
        theoryTab.onTabHidden()
        closeOverlay()

        var demoPlayback: ScorePlaybackEngine? = null
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(colors.bg)
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiKit.dp(this@MainActivity, 16), UiKit.dp(this@MainActivity, 12), UiKit.dp(this@MainActivity, 16), UiKit.dp(this@MainActivity, 10))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val backBtn = UiKit.makeChip(this, colors, "‹ Voltar", padH = 12, padV = 7, sizeSp = 13f).apply {
            setOnClickListener {
                demoPlayback?.stop()
                closeOverlay()
                roadmapTab.refresh()
            }
        }
        val lvlTag = UiKit.makeText(this, "Nível ${lesson.level}", 13f, colors.muted, medium = true, gravity = Gravity.CENTER).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        topBar.addView(backBtn)
        topBar.addView(lvlTag)
        topBar.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(this@MainActivity, 64), 1)
        })
        wrap.addView(topBar)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val bodyCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(this@MainActivity, 18), UiKit.dp(this@MainActivity, 6), UiKit.dp(this@MainActivity, 18), UiKit.dp(this@MainActivity, 28))
        }
        bodyCol.addView(UiKit.makeText(this, lesson.title, 22f, colors.text, medium = true, wrap = false).apply {
            setLineSpacing(0f, 1.15f)
        })
        bodyCol.addView(UiKit.makeText(this, lesson.summary, 13.5f, colors.muted, wrap = false).apply {
            setPadding(0, UiKit.dp(this@MainActivity, 5), 0, UiKit.dp(this@MainActivity, 16))
        })

        // Interactive demo score
        lesson.demoScore?.let { ds ->
            val pb = ScorePlaybackEngine(synth, { _, _ -> }, {})
            demoPlayback = pb
            val scCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = UiKit.cardDrawable(this@MainActivity, colors.surface, colors.border, 16f)
                setPadding(UiKit.dp(this@MainActivity, 10), UiKit.dp(this@MainActivity, 10), UiKit.dp(this@MainActivity, 10), UiKit.dp(this@MainActivity, 12))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiKit.dp(this@MainActivity, 14) }
                addView(ScoreCanvasView(this@MainActivity).apply {
                    score = ds
                    highlightBaixaria = lesson.highlightBaixaria
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                addView(UiKit.makeChip(this@MainActivity, colors, "▶ Ouvir exemplo", active = true, padH = 14, padV = 7, sizeSp = 12.5f).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        gravity = Gravity.CENTER_HORIZONTAL
                        topMargin = UiKit.dp(this@MainActivity, 6)
                    }
                    setOnClickListener { pb.start(ds) }
                })
            }
            bodyCol.addView(scCard)
        }

        // Interactive fretboard markers
        if (lesson.demoMarkers.isNotEmpty()) {
            bodyCol.addView(FretboardCanvasView(this).apply {
                markers = lesson.demoMarkers
                onFretTap = { _, _, midi -> synth.playNote(midi, 0.8f, 1.5f) }
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(this@MainActivity, 14) })
        }

        bodyCol.addView(UiKit.makeText(this, lesson.body, 15f, colors.text, wrap = false).apply {
            setLineSpacing(UiKit.dpf(this@MainActivity, 4f), 1.0f)
            setPadding(0, 0, 0, UiKit.dp(this@MainActivity, 16))
        })

        // Tip card
        val tipCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = UiKit.cardDrawable(this@MainActivity, colors.accentSoft, colors.accent, 14f)
            setPadding(UiKit.dp(this@MainActivity, 14), UiKit.dp(this@MainActivity, 12), UiKit.dp(this@MainActivity, 14), UiKit.dp(this@MainActivity, 12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(this@MainActivity, 18) }
            addView(UiKit.makeText(this@MainActivity, "Dica de Estudo", 12f, colors.accent, medium = true, wrap = false))
            addView(UiKit.makeText(this@MainActivity, lesson.tip, 13.5f, colors.text, wrap = false).apply {
                setPadding(0, UiKit.dp(this@MainActivity, 4), 0, 0)
            })
        }
        bodyCol.addView(tipCard)

        // Action shortcuts
        lesson.drillScopeId?.let { scId ->
            bodyCol.addView(UiKit.makeChip(this, colors, "Praticar no Treino com Mic ›", active = true, activeBg = colors.blue, activeFg = colors.bg, padH = 16, padV = 12, sizeSp = 14f).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiKit.dp(this@MainActivity, 8) }
                setOnClickListener {
                    demoPlayback?.stop()
                    closeOverlay()
                    switchTab(1)
                    drillTab.selectScope(scId)
                }
            })
        }
        lesson.pieceId?.let { pId ->
            bodyCol.addView(UiKit.makeChip(this, colors, "Abrir Peça no Repertório ›", active = true, activeBg = colors.text, activeFg = colors.bg, padH = 16, padV = 12, sizeSp = 14f).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiKit.dp(this@MainActivity, 8) }
                setOnClickListener {
                    demoPlayback?.stop()
                    openScoreStudio(pId)
                }
            })
        }

        val done = progress.isLessonDone(lesson.id)
        val doneBtn = UiKit.makeChip(
            this, colors,
            if (done) "✓ Lição Concluída" else "Concluir Lição",
            active = done, activeBg = colors.accent, activeFg = colors.bg,
            padH = 16, padV = 12, sizeSp = 14f
        ).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                val now = !progress.isLessonDone(lesson.id)
                progress.setLessonDone(lesson.id, now)
                text = if (now) "✓ Lição Concluída" else "Concluir Lição"
                UiKit.styleChip(this@MainActivity, this, colors, now, colors.accent, colors.bg)
                roadmapTab.refresh()
            }
        }
        bodyCol.addView(doneBtn)

        scroll.addView(bodyCol)
        wrap.addView(scroll)
        overlayHost.addView(wrap, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
    }

    private fun openLicensesSheet() {
        closeOverlay()
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(colors.bg)
        }
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiKit.dp(this@MainActivity, 16), UiKit.dp(this@MainActivity, 12), UiKit.dp(this@MainActivity, 16), UiKit.dp(this@MainActivity, 10))
        }
        topBar.addView(UiKit.makeChip(this, colors, "‹ Voltar", padH = 12, padV = 7, sizeSp = 13f).apply {
            setOnClickListener { closeOverlay() }
        })
        topBar.addView(UiKit.makeText(this, "Fontes & Licenças", 15f, colors.text, medium = true, gravity = Gravity.CENTER).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        topBar.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(this@MainActivity, 64), 1)
        })
        wrap.addView(topBar)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(this@MainActivity, 16), UiKit.dp(this@MainActivity, 4), UiKit.dp(this@MainActivity, 16), UiKit.dp(this@MainActivity, 28))
        }
        col.addView(UiKit.makeText(
            this,
            "Todas as 24 peças deste aplicativo são obras em Domínio Público Mundial (compositores falecidos até 1955 e obras publicadas até 1930) ou estudos originais CC0-1.0, seguras para uso educacional e comercial global.",
            13f, colors.muted, wrap = false
        ).apply { setPadding(0, 0, 0, UiKit.dp(this@MainActivity, 14)) })

        for (item in repo.getIndex()) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = UiKit.cardDrawable(this@MainActivity, colors.surface, colors.border, 14f)
                setPadding(UiKit.dp(this@MainActivity, 12), UiKit.dp(this@MainActivity, 10), UiKit.dp(this@MainActivity, 12), UiKit.dp(this@MainActivity, 10))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiKit.dp(this@MainActivity, 8) }
                addView(UiKit.makeText(this@MainActivity, "${item.title} — ${item.composer}", 13.5f, colors.text, medium = true, wrap = false))
                addView(UiKit.makeText(this@MainActivity, item.license, 11.5f, colors.accent, medium = true, wrap = false).apply {
                    setPadding(0, UiKit.dp(this@MainActivity, 2), 0, 0)
                })
                if (item.attribution.isNotEmpty()) {
                    addView(UiKit.makeText(this@MainActivity, item.attribution, 11.5f, colors.muted, wrap = false).apply {
                        setPadding(0, UiKit.dp(this@MainActivity, 2), 0, 0)
                    })
                }
            }
            col.addView(card)
        }
        scroll.addView(col)
        wrap.addView(scroll)
        overlayHost.addView(wrap, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
    }

    private fun closeOverlay() {
        activeStudio?.cleanup()
        activeStudio = null
        overlayHost.removeAllViews()
    }
}
