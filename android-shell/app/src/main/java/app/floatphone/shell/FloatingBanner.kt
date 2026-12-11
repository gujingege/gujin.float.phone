package app.floatphone.shell

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * 消息悬浮横幅。
 *
 * ColorOS / MIUI 等 ROM 常把系统 heads-up（横幅通知）拦掉，只留通知栏条目。
 * 这里改用 TYPE_APPLICATION_OVERLAY 在屏幕顶部直接画一条可点击的卡片，
 * 5 秒后自动收起，点击进入 App。
 *
 * 依赖 SYSTEM_ALERT_WINDOW（显示在其他应用上层）；未授权时静默跳过，
 * 仍走原来的普通通知，不影响主流程。
 */
object FloatingBanner {

    private const val DURATION_MS = 5_000L

    private val main = Handler(Looper.getMainLooper())
    private var current: View? = null

    fun canShow(context: Context): Boolean =
        runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)

    /** 在顶部弹出横幅；无权限或异常时什么都不做。 */
    fun show(context: Context, title: String, body: String) {
        if (!canShow(context)) return
        val app = context.applicationContext
        main.post {
            dismiss()
            runCatching { addWindow(app, title, body) }
        }
    }

    fun dismiss() {
        val view = current ?: return
        current = null
        runCatching {
            view.context.getSystemService(WindowManager::class.java)?.removeView(view)
        }
    }

    private fun addWindow(app: Context, title: String, body: String) {
        val wm = app.getSystemService(WindowManager::class.java) ?: return
        val view = buildCard(app, title, body)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            y = dp(app, 6f)
        }
        wm.addView(view, params)
        current = view
        view.translationY = -dp(app, 96f).toFloat()
        view.alpha = 0f
        view.animate().translationY(0f).alpha(1f).setDuration(200).start()
        // 只收起自己：期间若来了新消息，旧横幅的定时器不能把新横幅关掉
        main.postDelayed({ if (current === view) dismiss() }, DURATION_MS)
    }

    private fun buildCard(context: Context, title: String, body: String): View {
        val root = FrameLayout(context)

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 16f), dp(context, 12f), dp(context, 16f), dp(context, 12f))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 18f).toFloat()
                setColor(Color.parseColor("#F7FFFFFF"))
                setStroke(dp(context, 1f), Color.parseColor("#22000000"))
            }
            elevation = dp(context, 8f).toFloat()
        }

        card.addView(TextView(context).apply {
            text = if (title.isBlank()) "小手机" else title
            setTextColor(Color.parseColor("#111111"))
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })

        card.addView(TextView(context).apply {
            text = body
            setTextColor(Color.parseColor("#555555"))
            textSize = 13f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(context, 4f), 0, 0)
        })

        root.addView(
            card,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                leftMargin = dp(context, 12f)
                rightMargin = dp(context, 12f)
            },
        )

        root.setOnClickListener {
            dismiss()
            runCatching {
                context.startActivity(
                    Intent(context, MainActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP,
                    ),
                )
            }
        }
        return root
    }

    private fun dp(context: Context, value: Float): Int =
        (value * context.resources.displayMetrics.density).roundToInt()
}
