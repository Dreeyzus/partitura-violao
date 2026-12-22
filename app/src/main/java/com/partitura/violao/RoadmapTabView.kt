package com.partitura.violao

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Tab 1: Trilha Progressiva (8 Níveis · 24 Lições) with progress stats and expandable level cards.
 */
class RoadmapTabView(
    context: Context,
    private val progress: ProgressStore,
    private val onOpenLesson: (CurriculumData.LessonDef) -> Unit
) : ScrollView(context) {

    private val colors = ThemeColors(context)
    private val content = LinearLayout(context)
    private val expandedLevels = hashSetOf(1)

    init {
        isVerticalScrollBarEnabled = false
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(
            UiKit.dp(context, 16), UiKit.dp(context, 12),
            UiKit.dp(context, 16), UiKit.dp(context, 28)
        )
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        render()
    }

    fun refresh() {
        render()
    }

    private fun render() {
        content.removeAllViews()
        val ctx = context

        // Header
        content.addView(UiKit.makeText(ctx, "Trilha", 28f, colors.text, medium = true).apply {
            letterSpacing = -0.02f
        })
        content.addView(UiKit.makeText(
            ctx,
            "Do zero ao Choro e Improvisação no Jazz.",
            14f, colors.muted
        ).apply {
            setPadding(0, UiKit.dp(ctx, 4), 0, UiKit.dp(ctx, 16))
        })

        // Summary Stats Row
        val doneLessons = progress.completedLessonCount()
        val totalLessons = CurriculumData.LESSONS.size
        val notesRead = progress.totalNotesRead()
        val streak = progress.getStreakDays()

        val statsCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            background = UiKit.cardDrawable(ctx, colors.surface, colors.border, 18f)
            setPadding(UiKit.dp(ctx, 16), UiKit.dp(ctx, 14), UiKit.dp(ctx, 16), UiKit.dp(ctx, 14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 14) }
        }
        statsCard.addView(statBlock("$doneLessons/$totalLessons", "Lições", colors.accent))
        statsCard.addView(statBlock("$notesRead", "Notas lidas", colors.blue))
        statsCard.addView(statBlock("${streak}d", "Sequência", colors.amber))
        content.addView(statsCard)

        // Overall progress bar
        val pct = if (totalLessons == 0) 0f else doneLessons.toFloat() / totalLessons
        content.addView(progressBar(pct, colors.accent).apply {
            (layoutParams as LinearLayout.LayoutParams).bottomMargin = UiKit.dp(ctx, 18)
        })

        // Level cards
        for (lvl in CurriculumData.LEVELS) {
            val lessons = CurriculumData.LESSONS.filter { it.level == lvl.level }
            val lvlDone = lessons.count { progress.isLessonDone(it.id) }
            val isExpanded = expandedLevels.contains(lvl.level)

            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = UiKit.cardDrawable(ctx, colors.surface, colors.border, 18f)
                setPadding(UiKit.dp(ctx, 16), UiKit.dp(ctx, 14), UiKit.dp(ctx, 16), UiKit.dp(ctx, 14))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiKit.dp(ctx, 10) }
            }

            // Header Row
            val hdr = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            val badge = TextView(ctx).apply {
                text = lvl.level.toString()
                textSize = 14f
                setTextColor(if (lvlDone == lessons.size) colors.bg else colors.text)
                gravity = Gravity.CENTER
                includeFontPadding = false
                background = UiKit.pillDrawable(
                    ctx,
                    if (lvlDone == lessons.size) colors.accent else colors.surfaceActive,
                    Color.TRANSPARENT
                )
                layoutParams = LinearLayout.LayoutParams(UiKit.dp(ctx, 30), UiKit.dp(ctx, 30)).apply {
                    marginEnd = UiKit.dp(ctx, 12)
                }
            }

            val textCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(UiKit.makeText(ctx, lvl.title, 15.5f, colors.text, medium = true, wrap = false))
            textCol.addView(UiKit.makeText(ctx, lvl.subtitle, 12.5f, colors.muted, wrap = false).apply {
                setPadding(0, UiKit.dp(ctx, 2), 0, 0)
            })

            val countTv = UiKit.makeText(
                ctx,
                "$lvlDone/${lessons.size} ${if (isExpanded) "▴" else "▾"}",
                12.5f,
                if (lvlDone == lessons.size) colors.accent else colors.muted,
                medium = true
            )

            hdr.addView(badge)
            hdr.addView(textCol)
            hdr.addView(countTv)
            hdr.setOnClickListener {
                if (isExpanded) expandedLevels.remove(lvl.level) else expandedLevels.add(lvl.level)
                render()
            }
            card.addView(hdr)

            if (isExpanded) {
                val divider = View(ctx).apply {
                    setBackgroundColor(colors.border)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(ctx, 1)
                    ).apply {
                        topMargin = UiKit.dp(ctx, 12)
                        bottomMargin = UiKit.dp(ctx, 6)
                    }
                }
                card.addView(divider)

                for (lesson in lessons) {
                    val done = progress.isLessonDone(lesson.id)
                    val row = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(UiKit.dp(ctx, 4), UiKit.dp(ctx, 10), UiKit.dp(ctx, 4), UiKit.dp(ctx, 10))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                        )
                        setOnClickListener {
                            UiKit.animateTap(this)
                            onOpenLesson(lesson)
                        }
                    }

                    val dot = TextView(ctx).apply {
                        text = if (done) "✓" else "•"
                        textSize = 14f
                        gravity = Gravity.CENTER
                        includeFontPadding = false
                        setTextColor(if (done) colors.accent else colors.muted)
                        layoutParams = LinearLayout.LayoutParams(UiKit.dp(ctx, 22), UiKit.dp(ctx, 22)).apply {
                            marginEnd = UiKit.dp(ctx, 10)
                        }
                    }

                    val lCol = LinearLayout(ctx).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }
                    lCol.addView(UiKit.makeText(ctx, lesson.title, 14f, colors.text, medium = true, wrap = false))
                    lCol.addView(UiKit.makeText(ctx, lesson.summary, 12f, colors.muted, wrap = false).apply {
                        setPadding(0, UiKit.dp(ctx, 2), 0, 0)
                    })

                    val arrow = UiKit.makeText(ctx, "›", 18f, colors.muted)

                    row.addView(dot)
                    row.addView(lCol)
                    row.addView(arrow)
                    card.addView(row)
                }
            }

            content.addView(card)
        }
    }

    private fun statBlock(value: String, label: String, color: Int): LinearLayout {
        val ctx = context
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(UiKit.makeText(ctx, value, 20f, color, medium = true, gravity = Gravity.CENTER))
            addView(UiKit.makeText(ctx, label, 11.5f, colors.muted, gravity = Gravity.CENTER).apply {
                setPadding(0, UiKit.dp(ctx, 3), 0, 0)
            })
        }
    }

    private fun progressBar(fraction: Float, fillColor: Int): LinearLayout {
        val ctx = context
        val f = fraction.coerceIn(0f, 1f)
        val track = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            background = UiKit.pillDrawable(ctx, colors.surfaceActive, Color.TRANSPARENT)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(ctx, 6)
            )
        }
        val fill = View(ctx).apply {
            background = UiKit.pillDrawable(ctx, fillColor, Color.TRANSPARENT)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, f.coerceAtLeast(0.001f))
        }
        val rest = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, (1f - f).coerceAtLeast(0.001f))
        }
        if (f > 0f) track.addView(fill)
        track.addView(rest)
        return track
    }
}
