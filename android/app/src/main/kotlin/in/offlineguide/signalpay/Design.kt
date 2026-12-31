package `in`.offlineguide.signalpay

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.*
import com.google.zxing.common.BitMatrix
import kotlin.math.min
import kotlin.math.roundToInt

val FOREST = 0xff073f39.toInt()
val LIME = 0xffd3f879.toInt()
val PAPER = 0xfff5f7f3.toInt()
val INK = 0xff112f2a.toInt()
val MUTED = 0xff536d68.toInt()
val LINE = 0xffdce5de.toInt()
val MINT = 0xffe6f2eb.toInt()

fun Context.dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
fun Context.round(color: Int, radius: Int, border: Int? = null) = GradientDrawable().apply {
    cornerRadius = dp(radius).toFloat()
    setColor(color)
    if (border != null) setStroke(dp(1), border)
}
fun View.press(fill: Int, radius: Int, stroke: Int? = null, click: () -> Unit) {
    background = RippleDrawable(ColorStateList.valueOf(0x3379b787), context.round(fill, radius, stroke), null)
    isFocusable = true
    setOnClickListener { click() }
}
fun View.pad(x: Int, y: Int = x) = setPadding(context.dp(x), context.dp(y), context.dp(x), context.dp(y))
fun Context.column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
fun Context.row() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }

fun <T: View> LinearLayout.put(view: T, weight: Float = 0f, width: Int = -1, height: Int = -2): T {
    val w = if (weight > 0f && orientation == LinearLayout.HORIZONTAL) 0 else if (width > 0) context.dp(width) else width
    val h = if (height > 0) context.dp(height) else height
    addView(view, LinearLayout.LayoutParams(w, h, weight))
    return view
}
fun LinearLayout.gap(n: Int) {
    val vertical = orientation == LinearLayout.VERTICAL
    put(Space(context), width = if (vertical) 1 else n, height = if (vertical) n else 1)
}

private val faces = mutableMapOf<Boolean, Typeface>()
fun Context.face(bold: Boolean): Typeface = faces.getOrPut(bold) {
    val weight = if (bold) 800 else 550
    val fallback = if (bold) Typeface.DEFAULT_BOLD else Typeface.create("sans-serif-medium", Typeface.NORMAL)
    if (Build.VERSION.SDK_INT >= 26) {
        Typeface.Builder(assets, "fonts/Manrope.ttf")
            .setFontVariationSettings("'wght' $weight")
            .setWeight(weight)
            .build() ?: fallback
    } else fallback
}
fun Context.label(value: String, size: Int = 15, bold: Boolean = false, color: Int = INK) =
    TextView(this).apply {
        text = value
        setTextColor(color)
        textSize = size.toFloat()
        typeface = face(bold)
        setLineSpacing(dp(1).toFloat(), 1.04f)
        includeFontPadding = false
        if (size >= 20) letterSpacing = -.025f
    }

fun LinearLayout.text(value: String, size: Int = 15, bold: Boolean = false, color: Int = INK, weight: Float = 0f) =
    put(context.label(value, size, bold, color), weight)

fun LinearLayout.panel(fill: Int = Color.WHITE, padding: Int = 18): LinearLayout =
    put(context.column()).apply {
        background = context.round(fill, 21, if (fill == Color.WHITE) LINE else null)
        pad(padding)
    }

fun LinearLayout.note(value: String, warning: Boolean = false) = text(value, 14, false,
    if (warning) 0xff754402.toInt() else FOREST).apply {
        background = context.round(if (warning) 0xffffefce.toInt() else MINT, 15)
        pad(15)
    }

fun LinearLayout.action(value: String, fill: Int = FOREST, color: Int = Color.WHITE, weight: Float = 0f,
                        onClick: () -> Unit) = text(value, 16, true, color, weight).apply {
    gravity = Gravity.CENTER
    minHeight = context.dp(54)
    press(fill, 16, if (fill == Color.WHITE) LINE else null, onClick)
    pad(10, 12)
    accessibilityDelegate = object : View.AccessibilityDelegate() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: android.view.accessibility.AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            info.className = Button::class.java.name
        }
    }
}
fun LinearLayout.link(value: String, onClick: () -> Unit) =
    action(value, Color.TRANSPARENT, FOREST, onClick = onClick).apply {
        textSize = 14f
        minHeight = context.dp(48)
    }

fun LinearLayout.field(hintText: String, keyboard: Int, maxLength: Int, large: Boolean = false) =
    put(EditText(context)).apply {
        hint = hintText
        inputType = keyboard
        imeOptions = EditorInfo.IME_ACTION_DONE
        if (Build.VERSION.SDK_INT >= 26) imeOptions = imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        isSingleLine = true
        filters = arrayOf(InputFilter.LengthFilter(maxLength + 1))
        setTextColor(INK)
        setHintTextColor(MUTED)
        textSize = if (large) 28f else 17f
        typeface = context.face(large)
        background = context.round(Color.WHITE, 15, LINE)
        pad(16, 15)
        isSaveEnabled = false
        if (Build.VERSION.SDK_INT >= 26) importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
    }

fun LinearLayout.choices(labels: List<String>, initial: Int, pick: (Int) -> Unit) {
    val bar = put(context.row())
    fun draw(selected: Int) {
        bar.removeAllViews()
        labels.forEachIndexed { index, title ->
            if (index != 0) bar.gap(6)
            bar.action(title, if (index == selected) LIME else Color.WHITE, FOREST, 1f) {
                if (index != selected) {
                    draw(index)
                    pick(index)
                }
            }.apply {
                minHeight = context.dp(46)
                textSize = 14f
                isSelected = selected == index
                pad(4, 9)
            }
        }
    }
    draw(initial)
}

enum class Glyph { BACK, NEXT, PERSON, SHOP, QR, NFC, IMAGE, RELOAD, SIGNAL, SCAN, PHONE, HELP, COPY }

@android.annotation.SuppressLint("ViewConstructor") // Only constructed in Kotlin with an explicit icon.
class Symbol(ctx: Context, private val icon: Glyph, private val ink: Int = FOREST) : View(ctx) {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        style = Paint.Style.STROKE
        strokeWidth = if (icon == Glyph.SIGNAL) 3.5f else 1.9f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    override fun onDraw(c: Canvas) {
        val scale = min(min(width, height), context.dp(44)) / 42f
        c.translate(width / 2f - 12 * scale, height / 2f - 12 * scale)
        c.scale(scale, scale)
        fun line(x: Int, y: Int, u: Int, v: Int) = c.drawLine(x.toFloat(),y.toFloat(),u.toFloat(),v.toFloat(),pen)
        fun box(x: Int, y: Int, w: Int, h: Int) = c.drawRoundRect(x.toFloat(),y.toFloat(),(x+w).toFloat(),(y+h).toFloat(),1f,1f,pen)
        when (icon) {
            Glyph.BACK -> { line(4,12,20,12); line(4,12,11,5); line(4,12,11,19) }
            Glyph.NEXT -> { line(9,6,15,12); line(9,18,15,12) }
            Glyph.PERSON -> {
                c.drawCircle(12f,7f,4f,pen)
                c.drawArc(4f,14f,20f,26f,180f,180f,false,pen)
                line(4,20,20,20)
            }
            Glyph.SHOP -> {
                line(5,3,19,3); line(5,3,3,9); line(19,3,21,9)
                for (i in 3..15 step 6) c.drawArc(i.toFloat(),6f,i+6f,12f,0f,180f,false,pen)
                line(5,12,5,21); line(19,12,19,21); line(5,21,19,21); box(10,15,4,6)
            }
            Glyph.QR -> { box(3,3,7,7); box(14,3,7,7); box(3,14,7,7); line(14,14,14,18); line(14,18,18,18); line(21,14,21,15); line(21,20,21,21) }
            Glyph.NFC -> { box(2,2,20,20); line(7,16,7,8); line(7,8,16,16); line(16,16,16,8); line(11,4,11,8); line(12,16,12,20) }
            Glyph.IMAGE -> { box(3,3,18,18); line(4,18,9,12); line(9,12,12,15); line(12,15,15,11); line(15,11,20,17); c.drawCircle(8f,8f,1f,pen) }
            Glyph.RELOAD -> { c.drawArc(4f,4f,20f,20f,0f,310f,false,pen); line(18,3,18,8); line(13,8,18,8) }
            Glyph.SIGNAL -> { line(5,20,5,14); line(12,20,12,9); line(19,20,19,4) }
            Glyph.SCAN -> { for (i in 0..3) { line(2,8,2,2); line(2,2,8,2); box(6,6,4,4); c.rotate(90f,12f,12f) } }
            Glyph.PHONE -> { c.drawArc(4f,-11f,36f,21f,90f,90f,false,pen); line(4,5,9,5); line(9,5,9,9); line(9,9,7,11); line(20,21,20,16); line(20,16,16,16); line(16,16,14,18); line(7,11,14,18) }
            Glyph.HELP -> { c.drawCircle(12f,12f,10f,pen); c.drawArc(9f,6f,15f,12f,180f,255f,false,pen); line(13,12,12,14); line(12,17,12,17) }
            Glyph.COPY -> { box(8,7,12,15); line(4,17,4,3); line(4,3,16,3) }
        }
    }
}

fun LinearLayout.icon(icon: Glyph, size: Int = 44, color: Int = FOREST, fill: Int = MINT) =
    put(Symbol(context, icon, color), width = size, height = size).apply {
        background = context.round(fill, 14)
    }

fun LinearLayout.iconAction(icon: Glyph, description: String, size: Int = 48,
                            color: Int = FOREST, fill: Int = Color.WHITE, click: () -> Unit) =
    icon(icon, size, color, fill).apply {
        contentDescription = description
        press(fill, 16, if (fill == Color.WHITE) LINE else null, click)
    }

class HeroPanel(ctx: Context) : LinearLayout(ctx) {
    private val rings = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density
        color = 0xff9adfaa.toInt()
    }
    init {
        orientation = VERTICAL
        background = context.round(FOREST, 28)
        pad(20)
        clipToOutline = true
        setWillNotDraw(false)
    }
    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        for (i in 0..7) {
            rings.alpha = 54 - 7 * i
            c.drawCircle(width * .79f, height * .36f, min(width * .2f, context.dp(72).toFloat()) + context.dp(22 * i), rings)
        }
    }
}

// The decorative card deliberately doesn't contain a valid payment address.
class CardArt(ctx: Context) : View(ctx) {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(c: Canvas) {
        c.scale(width/110f, height/114f)
        pen.color = 0xff80c9a7.toInt()
        c.save()
        c.rotate(-10f,50f,52f)
        c.drawRoundRect(8f,10f,89f,104f,14f,14f,pen)
        c.restore()
        c.save()
        c.rotate(8f,60f,51f)
        pen.color = Color.WHITE
        c.drawRoundRect(18f,4f,100f,98f,14f,14f,pen)
        pen.color = FOREST
        for ((y, row) in listOf("111010111","101100101","111010111","000110000","101011101",
                "010101010","111001011","101010110","111011001").withIndex()) {
            for ((x, v) in row.withIndex()) if (v == '1') c.drawRect(32f+x*6,16f+y*6,38f+x*6,22f+y*6,pen)
        }
        c.drawRoundRect(38f,80f,80f,85f,3f,3f,pen)
        c.restore()
        c.drawCircle(89f,91f,20f,pen)
        pen.color = LIME
        c.drawCircle(89f,91f,17.5f,pen)
        pen.color = FOREST
        pen.textSize = 23f
        pen.typeface = Typeface.DEFAULT_BOLD
        c.drawText("₹",82f,99f,pen)
    }
}

@android.annotation.SuppressLint("ViewConstructor") // No XML inflation without a validated QR.
class QrView(ctx: Context, private val cells: BitMatrix) : View(ctx) {
    private val paint = Paint().apply { color = INK }
    override fun onMeasure(w: Int, h: Int) {
        val size = min(MeasureSpec.getSize(w), context.dp(330))
        setMeasuredDimension(MeasureSpec.getSize(w), size)
    }
    override fun onDraw(c: Canvas) {
        c.drawColor(Color.WHITE)
        val unit = min(width, height) / cells.width
        val left = (width - unit * cells.width) / 2
        val top = (height - unit * cells.height) / 2
        for (y in 0 until cells.height) for (x in 0 until cells.width) {
            if (cells[x,y]) c.drawRect((left+x*unit).toFloat(), (top+y*unit).toFloat(),
                (left+(x+1)*unit).toFloat(), (top+(y+1)*unit).toFloat(), paint)
        }
    }
}
