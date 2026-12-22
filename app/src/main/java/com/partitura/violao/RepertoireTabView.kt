package com.partitura.violao

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Tab 3: Repertório — 24 verified Worldwide Public Domain guitar scores filterable by style.
 */
class RepertoireTabView(
    context: Context,
    private val repo: ScoreRepository,
    private val progress: ProgressStore,
    private val onOpenScore: (ScoreSummary) -> Unit
) : ScrollView(context) {

    private val colors = ThemeColors(context)
    private val content = LinearLayout(context)
    private var selectedCategory = "Todas"
    private val categories = listOf("Todas", "Clássico", "Choro", "Barroco", "Jazz / Rag")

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

    fun refresh() = render()

    private fun render() {
        content.removeAllViews()
        val ctx = context
        val all = repo.getIndex()
        val masteredCount = progress.masteredPieceCount()

        content.addView(UiKit.makeText(ctx, "Repertório", 28f, colors.text, medium = true).apply {
            letterSpacing = -0.02f
        })
        content.addView(UiKit.makeText(
            ctx,
            "${all.size} peças em Domínio Público Mundial · $masteredCount dominadas",
            13.5f, colors.muted
        ).apply { setPadding(0, UiKit.dp(ctx, 4), 0, UiKit.dp(ctx, 14)) })

        // Category pills
        val fScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 14) }
        }
        val fRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        for (cat in categories) {
            val chip = UiKit.makeChip(
                ctx, colors, cat,
                active = (cat == selectedCategory),
                padH = 14, padV = 7, sizeSp = 13f
            ).apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = UiKit.dp(ctx, 6)
                setOnClickListener { selectedCategory = cat; render() }
            }
            fRow.addView(chip)
        }
        fScroll.addView(fRow)
        content.addView(fScroll)

        val filtered = if (selectedCategory == "Todas") all else all.filter { it.category == selectedCategory }

        for (item in filtered) {
            val mastered = progress.isPieceMastered(item.id)
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = UiKit.cardDrawable(ctx, colors.surface, colors.border, 16f)
                setPadding(UiKit.dp(ctx, 14), UiKit.dp(ctx, 13), UiKit.dp(ctx, 14), UiKit.dp(ctx, 13))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiKit.dp(ctx, 9) }
                setOnClickListener {
                    UiKit.animateTap(this)
                    onOpenScore(item)
                }
            }

            val lvlBadge = TextView(ctx).apply {
                text = "N${item.level}"
                textSize = 12f
                gravity = Gravity.CENTER
                includeFontPadding = false
                setTextColor(if (mastered) colors.bg else colors.text)
                background = UiKit.pillDrawable(
                    ctx,
                    if (mastered) colors.accent else colors.surfaceActive,
                    Color.TRANSPARENT
                )
                layoutParams = LinearLayout.LayoutParams(UiKit.dp(ctx, 36), UiKit.dp(ctx, 30)).apply {
                    marginEnd = UiKit.dp(ctx, 12)
                }
            }

            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(UiKit.makeText(ctx, item.title, 14.5f, colors.text, medium = true, wrap = false).apply {
                maxLines = 1
            })
            val meta = "${item.composer} (${item.year}) · ${item.category} · ${item.beatsPerMeasure}/${item.beatUnit}"
            col.addView(UiKit.makeText(ctx, meta, 12f, colors.muted, wrap = false).apply {
                maxLines = 1
                setPadding(0, UiKit.dp(ctx, 3), 0, 0)
            })

            val chevron = UiKit.makeText(
                ctx,
                if (mastered) "✓" else "›",
                16f,
                if (mastered) colors.accent else colors.muted,
                medium = mastered
            )

            card.addView(lvlBadge)
            card.addView(col)
            card.addView(chevron)
            content.addView(card)
        }
    }
}
