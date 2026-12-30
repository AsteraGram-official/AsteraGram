package com.asteragram.messenger.preferences.appearance

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import com.asteragram.messenger.glassMessages
import com.asteragram.messenger.preferences.BasePreferencesActivity
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.io.File

/** AsteraGram: picks between the usual Telegram theme and the bundled black and white themes. */
class AsteraThemePickerActivity : BasePreferencesActivity() {

    private enum class Option(val asset: String?, val themeName: String?, val title: Int) {
        TELEGRAM(null, null, R.string.AsteraThemePickerTelegram),
        NOIR("asteragram_noir.attheme", "AsteraGram Noir", R.string.AsteraThemePickerNoir),
        CLOUD("asteragram_cloud.attheme", "AsteraGram Cloud", R.string.AsteraThemePickerCloud);

        val themeKey: String? get() = themeName?.let { "$it.attheme" }
    }

    private var previews: PreviewsView? = null

    override fun getTitle(): String = getString(R.string.AsteraThemePicker)

    override fun createView(context: Context): View {
        val options = Option.entries.map { option ->
            PreviewsView.Card(getString(option.title), colorsFor(context, option))
        }
        previews = PreviewsView(context, options) { index, view -> apply(Option.entries[index], view) }
        previews?.selected = selectedOption().ordinal
        return super.createView(context)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        previews?.let { items.add(UItem.asCustom(it)) }
        items.add(UItem.asShadow(getString(R.string.AsteraThemePickerInfo)))
    }

    private fun selectedOption(): Option {
        val key = Theme.getActiveTheme()?.getKey()
        return Option.entries.firstOrNull { it.themeKey != null && it.themeKey == key } ?: Option.TELEGRAM
    }

    private fun apply(option: Option, from: View) {
        val ctx = context ?: return
        try {
            val themeInfo = if (option.asset == null) {
                Theme.getTheme("Blue")
            } else {
                val tmp = File(ctx.cacheDir, option.asset)
                ctx.assets.open("astera_themes/${option.asset}").use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
                Theme.installBundledThemeFile(tmp, option.themeName!!)
            }
            if (themeInfo == null) {
                showError()
                return
            }
            if (option.asset != null) {
                Theme.turnOffAutoNight(this)
            }
            previews?.selected = option.ordinal
            if (themeInfo != Theme.getActiveTheme()) {
                Theme.switchThemeWithReveal(themeInfo, false, -1, from)
            }
        } catch (e: Exception) {
            FileLog.e(e)
            showError()
        }
    }

    private fun showError() {
        BulletinFactory.of(this).createErrorBulletin(getString(R.string.AsteraThemePickerError)).show()
    }

    private fun colorsFor(context: Context, option: Option): Map<String, Int> {
        if (option.asset == null) {
            return mapOf(
                "actionBarDefault" to Theme.getDefaultColor(Theme.key_actionBarDefault),
                "actionBarDefaultTitle" to Theme.getDefaultColor(Theme.key_actionBarDefaultTitle),
                "chat_wallpaper" to 0xFFC9DAE6.toInt(),
                "chat_inBubble" to Theme.getDefaultColor(Theme.key_chat_inBubble),
                "chat_outBubble" to Theme.getDefaultColor(Theme.key_chat_outBubble),
                "chat_messageTextIn" to Theme.getDefaultColor(Theme.key_chat_messageTextIn),
                "chat_messageTextOut" to Theme.getDefaultColor(Theme.key_chat_messageTextOut),
                "chat_messagePanelBackground" to Theme.getDefaultColor(Theme.key_chat_messagePanelBackground),
                "chat_messagePanelHint" to Theme.getDefaultColor(Theme.key_chat_messagePanelHint),
                "chat_messagePanelSend" to Theme.getDefaultColor(Theme.key_chat_messagePanelSend),
                "avatar_backgroundBlue" to Theme.getDefaultColor(Theme.key_avatar_backgroundBlue)
            )
        }
        val result = HashMap<String, Int>()
        try {
            context.assets.open("astera_themes/${option.asset}").bufferedReader().useLines { lines ->
                for (line in lines) {
                    if (line.startsWith("WPS")) break
                    val eq = line.indexOf('=')
                    if (eq <= 0) continue
                    line.substring(eq + 1).trim().toIntOrNull()?.let { result[line.substring(0, eq)] = it }
                }
            }
        } catch (e: Exception) {
            FileLog.e(e)
        }
        if (glassMessages) {
            // about what the chat looks like: a patterned wallpaper, and the same glass for both sides
            val noir = option == Option.NOIR
            result["chat_wallpaper"] = if (noir) 0xFF303036.toInt() else 0xFFC3CAD5.toInt()
            result["chat_inBubble"] = if (noir) 0xFF4A4A52.toInt() else 0xFFF1F3F7.toInt()
            result["chat_outBubble"] = if (noir) 0xFF6A6A75.toInt() else 0xFFDCE1EA.toInt()
            result["chat_messageTextOut"] = if (noir) 0xFFFFFFFF.toInt() else 0xFF111114.toInt()
        }
        return result
    }

    @SuppressLint("ViewConstructor")
    private class PreviewsView(
        context: Context,
        cards: List<Card>,
        private val onPick: (Int, View) -> Unit
    ) : LinearLayout(context) {

        class Card(val title: String, val colors: Map<String, Int>)

        private val cardViews = cards.mapIndexed { index, card -> CardView(context, card, index) }

        var selected: Int = 0
            set(value) {
                field = value
                cardViews.forEach { it.invalidate() }
            }

        init {
            orientation = HORIZONTAL
            setPadding(dp(12f), dp(14f), dp(12f), dp(10f))
            for (view in cardViews) {
                addView(view, LayoutHelper.createLinear(0, 196, 1f, 4, 0, 4, 0))
            }
        }

        private inner class CardView(context: Context, private val card: Card, private val index: Int) : View(context) {
            private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
            private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
            private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = dp(13f).toFloat()
                textAlign = Paint.Align.CENTER
                typeface = AndroidUtilities.bold()
            }
            private val rect = RectF()
            private val clip = Path()

            init {
                isClickable = true
                contentDescription = card.title
            }

            private fun color(key: String, fallback: Int): Int = card.colors[key] ?: fallback

            @SuppressLint("ClickableViewAccessibility")
            override fun onTouchEvent(event: MotionEvent): Boolean {
                if (event.action == MotionEvent.ACTION_UP && event.x in 0f..width.toFloat() && event.y in 0f..height.toFloat()) {
                    performClick()
                }
                return true
            }

            override fun performClick(): Boolean {
                super.performClick()
                onPick(index, this)
                return true
            }

            override fun onDraw(canvas: Canvas) {
                val w = width.toFloat()
                val phoneH = height - dp(26f).toFloat()
                val r = dp(14f).toFloat()
                val isSelected = selected == index
                rect.set(dp(2f).toFloat(), dp(2f).toFloat(), w - dp(2f), phoneH)

                canvas.save()
                clip.reset()
                clip.addRoundRect(rect, r, r, Path.Direction.CW)
                canvas.clipPath(clip)

                val bg = color("chat_wallpaper", color("windowBackgroundGray", 0xFF101010.toInt()))
                fill.color = bg
                canvas.drawRect(rect, fill)

                // top bar with an avatar and a name line
                val barH = dp(26f).toFloat()
                fill.color = color("actionBarDefault", 0xFF000000.toInt())
                canvas.drawRect(rect.left, rect.top, rect.right, rect.top + barH, fill)
                fill.color = color("avatar_backgroundBlue", 0xFF4A4A4C.toInt())
                canvas.drawCircle(rect.left + dp(14f), rect.top + barH / 2, dp(7f).toFloat(), fill)
                fill.color = color("actionBarDefaultTitle", 0xFFFFFFFF.toInt())
                line(canvas, rect.left + dp(26f), rect.top + barH / 2, rect.width() * 0.38f)

                // bubbles
                val inBubble = color("chat_inBubble", 0xFF262626.toInt())
                val outBubble = color("chat_outBubble", 0xFFFFFFFF.toInt())
                val inText = color("chat_messageTextIn", 0xFFFFFFFF.toInt())
                val outText = color("chat_messageTextOut", 0xFF000000.toInt())
                var y = rect.top + barH + dp(10f)
                y = bubble(canvas, y, false, rect.width() * 0.62f, 2, inBubble, inText)
                y = bubble(canvas, y + dp(6f), true, rect.width() * 0.55f, 1, outBubble, outText)
                bubble(canvas, y + dp(6f), false, rect.width() * 0.48f, 1, inBubble, inText)

                // input panel with the send button
                val panelH = dp(26f).toFloat()
                val panelTop = rect.bottom - panelH
                fill.color = color("chat_messagePanelBackground", 0xFF000000.toInt())
                canvas.drawRect(rect.left, panelTop, rect.right, rect.bottom, fill)
                fill.color = color("chat_messagePanelHint", 0xFF8E8E93.toInt())
                line(canvas, rect.left + dp(10f), panelTop + panelH / 2, rect.width() * 0.4f)
                fill.color = color("chat_messagePanelSend", 0xFF3D3D3F.toInt())
                val cx = rect.right - dp(14f)
                val cy = panelTop + panelH / 2
                canvas.drawCircle(cx, cy, dp(8f).toFloat(), fill)
                fill.color = 0xFFFFFFFF.toInt()
                val a = dp(3f).toFloat()
                clip.reset()
                clip.moveTo(cx - a, cy - a * 1.2f)
                clip.lineTo(cx + a * 1.4f, cy)
                clip.lineTo(cx - a, cy + a * 1.2f)
                clip.close()
                canvas.drawPath(clip, fill)
                canvas.restore()

                stroke.strokeWidth = if (isSelected) dp(2.5f).toFloat() else dp(1f).toFloat()
                stroke.color = if (isSelected) Theme.getColor(Theme.key_featuredStickers_addButton) else Theme.getColor(Theme.key_divider)
                canvas.drawRoundRect(rect, r, r, stroke)

                titlePaint.color = Theme.getColor(if (isSelected) Theme.key_windowBackgroundWhiteBlackText else Theme.key_windowBackgroundWhiteGrayText)
                canvas.drawText(card.title, w / 2, height - dp(7f).toFloat(), titlePaint)
            }

            private fun line(canvas: Canvas, x: Float, cy: Float, len: Float) {
                val h = dp(3f).toFloat()
                canvas.drawRoundRect(x, cy - h / 2, x + len, cy + h / 2, h / 2, h / 2, fill)
            }

            private fun bubble(canvas: Canvas, top: Float, out: Boolean, bw: Float, lines: Int, bubbleColor: Int, textColor: Int): Float {
                val bh = dp(10f) + lines * dp(7f).toFloat()
                val left = if (out) rect.right - dp(8f) - bw else rect.left + dp(8f)
                fill.color = bubbleColor
                val rr = dp(8f).toFloat()
                canvas.drawRoundRect(left, top, left + bw, top + bh, rr, rr, fill)
                fill.color = textColor
                for (i in 0 until lines) {
                    val len = if (i == lines - 1 && lines > 1) bw * 0.5f else bw - dp(14f)
                    line(canvas, left + dp(7f), top + dp(8.5f) + i * dp(7f), len)
                }
                return top + bh
            }
        }
    }
}
