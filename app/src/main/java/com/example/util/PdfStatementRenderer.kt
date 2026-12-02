package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import com.example.R
import com.example.data.model.DeductionRecord
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.ui.viewmodel.MonthlySummaryState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

internal enum class PdfBoxAlign {
    LEFT,
    RIGHT,
    CENTER
}

internal interface PdfPageSession {
    fun beginPage(pageNumber: Int, width: Int, height: Int): Canvas
    fun endPage()
}

private class AndroidPdfPageSession(
    private val pdfDocument: PdfDocument
) : PdfPageSession {
    private var activePage: PdfDocument.Page? = null

    override fun beginPage(pageNumber: Int, width: Int, height: Int): Canvas {
        val page = pdfDocument.startPage(
            PdfDocument.PageInfo.Builder(width, height, pageNumber).create()
        )
        activePage = page
        return page.canvas
    }

    override fun endPage() {
        activePage?.let { pdfDocument.finishPage(it) }
        activePage = null
    }
}

internal object PdfStatementRenderer {

    private val COLOR_PAGE_BG = Color.rgb(248, 250, 252)
    private val COLOR_BANNER_DARK = Color.rgb(4, 57, 39)
    private val COLOR_SUBSTRIP_BG = Color.rgb(236, 253, 245)
    private val COLOR_SUBSTRIP_BORDER = Color.rgb(167, 243, 208)
    private val COLOR_TABLE_HEADER_BG = Color.rgb(6, 95, 70)
    private val COLOR_ZEBRA_ALT = Color.rgb(248, 250, 252)
    private val COLOR_ROW_BORDER = Color.rgb(226, 232, 240)
    private val COLOR_TEXT_PRIMARY = Color.rgb(15, 23, 42)
    private val COLOR_TEXT_MUTED = Color.rgb(71, 85, 105)
    private val COLOR_TEXT_FOOTER = Color.rgb(100, 116, 139)
    private val COLOR_EMERALD_POSITIVE = Color.rgb(4, 120, 87)
    private val COLOR_TOTAL_BG = Color.rgb(236, 253, 245)
    private val COLOR_TOTAL_BORDER = Color.rgb(5, 150, 105)
    private val COLOR_TOTAL_TEXT = Color.rgb(6, 95, 70)
    private val COLOR_DEDUCTION_TEXT = Color.rgb(220, 38, 38)
    private val COLOR_DEDUCTION_TOTAL_BG = Color.rgb(254, 242, 242)
    private val COLOR_NIGHT_PILL_BG = Color.rgb(224, 231, 255)
    private val COLOR_NIGHT_PILL_TEXT = Color.rgb(55, 48, 163)
    private val COLOR_TIFFIN_PILL_BG = Color.rgb(254, 243, 199)
    private val COLOR_TIFFIN_PILL_TEXT = Color.rgb(146, 64, 14)

    fun drawBoxText(
        c: Canvas,
        paint: Paint,
        textPaint: TextPaint,
        text: String,
        boxLeftX: Float,
        baselineY: Float,
        boxWidth: Float,
        isRtl: Boolean,
        visualAlign: PdfBoxAlign = if (isRtl) PdfBoxAlign.RIGHT else PdfBoxAlign.LEFT
    ) {
        if (text.isEmpty()) return
        textPaint.set(paint)
        textPaint.textAlign = Paint.Align.LEFT
        val safeWidth = boxWidth.coerceAtLeast(24f).toInt()
        val ellipsized = TextUtils.ellipsize(
            text,
            textPaint,
            safeWidth.toFloat(),
            TextUtils.TruncateAt.END
        )
        val layoutAlign = when (visualAlign) {
            PdfBoxAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
            PdfBoxAlign.LEFT -> if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
            PdfBoxAlign.RIGHT -> if (isRtl) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE
        }
        val dir = if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR
        val layout = StaticLayout.Builder.obtain(
            ellipsized,
            0,
            ellipsized.length,
            textPaint,
            safeWidth
        )
            .setAlignment(layoutAlign)
            .setTextDirection(dir)
            .setLineSpacing(0f, 1f)
            .setIncludePad(false)
            .setMaxLines(1)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

        val firstLineBaseline = layout.getLineBaseline(0).toFloat()
        c.save()
        c.translate(boxLeftX, baselineY - firstLineBaseline)
        layout.draw(c)
        c.restore()
    }

    fun drawFooterWithPage(
        c: Canvas,
        paint: Paint,
        textPaint: TextPaint,
        lctx: Context,
        pageWidth: Int,
        pageHeight: Int,
        pageNumber: Int,
        isRtl: Boolean
    ) {
        val savedColor = paint.color
        val savedSize = paint.textSize
        val savedTypeface = paint.typeface

        paint.color = COLOR_TEXT_FOOTER
        paint.textSize = 9f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)

        val generatedBy = lctx.getString(R.string.pdf_generated_by)
        val pageText = lctx.getString(R.string.pdf_page_fmt, pageNumber)
        val combined = "$generatedBy  •  $pageText"

        drawBoxText(
            c = c,
            paint = paint,
            textPaint = textPaint,
            text = combined,
            boxLeftX = 36f,
            baselineY = pageHeight - 34f,
            boxWidth = pageWidth - 72f,
            isRtl = isRtl,
            visualAlign = PdfBoxAlign.CENTER
        )

        paint.color = savedColor
        paint.textSize = savedSize
        paint.typeface = savedTypeface
    }

    fun renderBankStatementPages(
        pdfDocument: PdfDocument,
        lctx: Context,
        resolvedTag: String,
        isRtl: Boolean,
        selectedMonth: String,
        summary: MonthlySummaryState,
        otRecords: List<OvertimeRecord>,
        pieceRecords: List<PieceRateRecord>,
        deductions: List<DeductionRecord>,
        startPageNumber: Int = 2,
        pageWidth: Int = 595,
        pageHeight: Int = 842
    ): Int {
        return renderBankStatementPages(
            session = AndroidPdfPageSession(pdfDocument),
            lctx = lctx,
            resolvedTag = resolvedTag,
            isRtl = isRtl,
            selectedMonth = selectedMonth,
            summary = summary,
            otRecords = otRecords,
            pieceRecords = pieceRecords,
            deductions = deductions,
            startPageNumber = startPageNumber,
            pageWidth = pageWidth,
            pageHeight = pageHeight
        )
    }

    fun renderBankStatementPages(
        session: PdfPageSession,
        lctx: Context,
        resolvedTag: String,
        isRtl: Boolean,
        selectedMonth: String,
        summary: MonthlySummaryState,
        otRecords: List<OvertimeRecord>,
        pieceRecords: List<PieceRateRecord>,
        deductions: List<DeductionRecord>,
        startPageNumber: Int = 2,
        pageWidth: Int = 595,
        pageHeight: Int = 842
    ): Int {
        val paint = Paint().apply { isAntiAlias = true }
        val textPaint = TextPaint(paint)
        val isBnDigits = resolvedTag == "bn"
        val marginX = 36f
        val tableWidth = pageWidth - marginX * 2f

        val sortedOt = otRecords.sortedWith(compareBy<OvertimeRecord> { it.date }.thenBy { it.createdAt })
        val sortedPiece = pieceRecords.sortedWith(compareBy<PieceRateRecord> { it.date }.thenBy { it.createdAt })
        val sortedDeductions = deductions.sortedWith(compareBy<DeductionRecord> { it.date }.thenBy { it.createdAt })

        val formattedMonth = LanguageManager.formatYearMonth(selectedMonth, resolvedTag)
        val companyName = summary.companyName.ifBlank { lctx.getString(R.string.default_company_name) }
        val formattedGrade = LanguageManager.formatDisplayGrade(lctx, summary.grade, resolvedTag)
        val designationPart = if (formattedGrade.isNotBlank()) {
            "${summary.designation} ($formattedGrade)"
        } else {
            summary.designation
        }.trim()
        val metaItems = listOfNotNull(
            summary.userName.takeIf { it.isNotBlank() }?.let { lctx.getString(R.string.worker_name_colon_fmt, it) },
            summary.workerId.takeIf { it.isNotBlank() }?.let { lctx.getString(R.string.card_id_colon_fmt, it) },
            designationPart.takeIf { it.isNotBlank() }
        ).joinToString("  •  ")

        var currentPageNumber = startPageNumber
        var canvas = session.beginPage(currentPageNumber, pageWidth, pageHeight)

        fun drawStatementPageHeader(): Float {
            paint.style = Paint.Style.FILL
            paint.color = COLOR_PAGE_BG
            canvas.drawRect(24f, 24f, pageWidth - 24f, pageHeight - 24f, paint)

            // Deep Emerald Statement Banner
            paint.color = COLOR_BANNER_DARK
            canvas.drawRect(24f, 24f, pageWidth - 24f, 76f, paint)

            paint.color = Color.WHITE
            paint.textSize = 13.5f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            drawBoxText(
                c = canvas,
                paint = paint,
                textPaint = textPaint,
                text = companyName,
                boxLeftX = marginX,
                baselineY = 46f,
                boxWidth = tableWidth,
                isRtl = isRtl,
                visualAlign = if (isRtl) PdfBoxAlign.RIGHT else PdfBoxAlign.LEFT
            )

            paint.color = Color.rgb(209, 250, 229)
            paint.textSize = 10f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            drawBoxText(
                c = canvas,
                paint = paint,
                textPaint = textPaint,
                text = lctx.getString(R.string.pdf_statement_header_title, formattedMonth),
                boxLeftX = marginX,
                baselineY = 64f,
                boxWidth = tableWidth,
                isRtl = isRtl,
                visualAlign = if (isRtl) PdfBoxAlign.RIGHT else PdfBoxAlign.LEFT
            )

            // Worker Identity Sub-Strip
            paint.color = COLOR_SUBSTRIP_BG
            canvas.drawRect(24f, 76f, pageWidth - 24f, 98f, paint)
            paint.color = COLOR_SUBSTRIP_BORDER
            paint.strokeWidth = 1f
            canvas.drawLine(24f, 98f, pageWidth - 24f, 98f, paint)

            if (metaItems.isNotBlank()) {
                paint.color = COLOR_TOTAL_TEXT
                paint.textSize = 9.2f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                drawBoxText(
                    c = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    text = metaItems,
                    boxLeftX = marginX,
                    baselineY = 91f,
                    boxWidth = tableWidth,
                    isRtl = isRtl,
                    visualAlign = if (isRtl) PdfBoxAlign.RIGHT else PdfBoxAlign.LEFT
                )
            }

            return 118f
        }

        var y = drawStatementPageHeader()

        fun ensureSpace(neededHeight: Float, onRepeatHeader: (() -> Unit)? = null) {
            if (y + neededHeight > pageHeight - 54f) {
                drawFooterWithPage(canvas, paint, textPaint, lctx, pageWidth, pageHeight, currentPageNumber, isRtl)
                session.endPage()
                currentPageNumber++
                canvas = session.beginPage(currentPageNumber, pageWidth, pageHeight)
                y = drawStatementPageHeader()
                onRepeatHeader?.invoke()
            }
        }

        fun buildStaticLayout(
            text: String,
            width: Float,
            textSize: Float,
            typeface: Typeface,
            align: PdfBoxAlign,
            maxLines: Int = 2
        ): StaticLayout {
            paint.textSize = textSize
            paint.typeface = typeface
            textPaint.set(paint)
            textPaint.textAlign = Paint.Align.LEFT
            val safeWidth = width.coerceAtLeast(24f).toInt()
            val layoutAlign = when (align) {
                PdfBoxAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
                PdfBoxAlign.LEFT -> if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
                PdfBoxAlign.RIGHT -> if (isRtl) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE
            }
            val dir = if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR
            return StaticLayout.Builder.obtain(text, 0, text.length, textPaint, safeWidth)
                .setAlignment(layoutAlign)
                .setTextDirection(dir)
                .setLineSpacing(1f, 1.08f)
                .setIncludePad(false)
                .setMaxLines(maxLines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()
        }

        fun drawStaticLayoutAt(layout: StaticLayout, x: Float, topY: Float, color: Int) {
            textPaint.color = color
            // Update internal paint color on the layout
            layout.paint.color = color
            canvas.save()
            canvas.translate(x, topY)
            layout.draw(canvas)
            canvas.restore()
        }

        fun drawSectionHeading(title: String) {
            ensureSpace(54f)
            paint.style = Paint.Style.FILL
            paint.color = COLOR_BANNER_DARK
            paint.textSize = 11.5f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            drawBoxText(
                c = canvas,
                paint = paint,
                textPaint = textPaint,
                text = title,
                boxLeftX = marginX,
                baselineY = y + 12f,
                boxWidth = tableWidth,
                isRtl = isRtl,
                visualAlign = if (isRtl) PdfBoxAlign.RIGHT else PdfBoxAlign.LEFT
            )
            y += 20f
        }

        fun drawColumnHeaderRow(columns: List<Triple<String, Float, PdfBoxAlign>>) {
            val headerHeight = 23f
            paint.style = Paint.Style.FILL
            paint.color = COLOR_TABLE_HEADER_BG
            canvas.drawRect(marginX, y, marginX + tableWidth, y + headerHeight, paint)

            paint.color = Color.WHITE
            paint.textSize = 9f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

            val orderedCols = if (isRtl) columns.reversed() else columns
            var colX = marginX
            for ((label, colW, baseAlign) in orderedCols) {
                val effectiveAlign = if (isRtl) {
                    when (baseAlign) {
                        PdfBoxAlign.LEFT -> PdfBoxAlign.RIGHT
                        PdfBoxAlign.RIGHT -> PdfBoxAlign.LEFT
                        PdfBoxAlign.CENTER -> PdfBoxAlign.CENTER
                    }
                } else baseAlign
                drawBoxText(
                    c = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    text = label,
                    boxLeftX = colX + 6f,
                    baselineY = y + 15f,
                    boxWidth = colW - 12f,
                    isRtl = isRtl,
                    visualAlign = effectiveAlign
                )
                colX += colW
            }
            y += headerHeight
        }

        fun drawEmptyStatementRow(message: String) {
            val rowH = 28f
            ensureSpace(rowH)
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            canvas.drawRect(marginX, y, marginX + tableWidth, y + rowH, paint)
            paint.color = COLOR_ROW_BORDER
            paint.strokeWidth = 0.8f
            canvas.drawLine(marginX, y + rowH, marginX + tableWidth, y + rowH, paint)

            paint.color = COLOR_TEXT_MUTED
            paint.textSize = 9f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
            drawBoxText(
                c = canvas,
                paint = paint,
                textPaint = textPaint,
                text = message,
                boxLeftX = marginX + 8f,
                baselineY = y + 17.5f,
                boxWidth = tableWidth - 16f,
                isRtl = isRtl,
                visualAlign = PdfBoxAlign.CENTER
            )
            y += rowH
        }

        fun drawBadgePill(text: String, startX: Float, topY: Float, bgColor: Int, textColor: Int): Float {
            paint.textSize = 7.4f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            val textW = paint.measureText(text)
            val pillW = textW + 10f
            val pillH = 13f
            paint.style = Paint.Style.FILL
            paint.color = bgColor
            val rect = RectF(startX, topY, startX + pillW, topY + pillH)
            canvas.drawRoundRect(rect, 3.5f, 3.5f, paint)
            paint.color = textColor
            drawBoxText(
                c = canvas,
                paint = paint,
                textPaint = textPaint,
                text = text,
                boxLeftX = startX + 3f,
                baselineY = topY + 9.2f,
                boxWidth = pillW - 6f,
                isRtl = false,
                visualAlign = PdfBoxAlign.CENTER
            )
            return pillW + 4f
        }

        // =========================================================================
        // ATTENDANCE & OFF-DAY SUMMARY STRIP (Weekly Off strictly separate from Holidays)
        // =========================================================================
        val statementCounts = if (sortedOt.isNotEmpty()) {
            OtCalendarHelper.computeShiftAttendanceCounts(sortedOt)
        } else {
            ShiftAttendanceCounts(
                regularDutyDays = summary.regularDutyDays,
                dayShiftDays = summary.dayShiftDays,
                nightShiftDays = summary.nightShiftDays,
                holidayDutyDays = summary.holidayDutyDays,
                holidayOffDays = summary.holidayOffDays,
                weeklyOffDays = summary.weeklyOffDays,
                leaveDays = summary.leaveDays,
                absentDays = summary.absentDays
            )
        }
        val hasWorkedHolidays = statementCounts.holidayDutyDays > 0
        val summaryCardH = if (hasWorkedHolidays) 60f else 43f
        ensureSpace(summaryCardH + 22f)

        drawSectionHeading(lctx.getString(R.string.pdf_attendance_shift_title))
        val summaryRect = RectF(marginX, y, marginX + tableWidth, y + summaryCardH)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawRoundRect(summaryRect, 6f, 6f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 0.9f
        paint.color = COLOR_ROW_BORDER
        canvas.drawRoundRect(summaryRect, 6f, 6f, paint)
        paint.style = Paint.Style.FILL

        val halfColW = (tableWidth - 28f) / 2f
        val leftSlotX = marginX + 10f
        val rightSlotX = leftSlotX + halfColW + 8f
        val primarySlotX = if (isRtl) rightSlotX else leftSlotX
        val secondarySlotX = if (isRtl) leftSlotX else rightSlotX
        val slotAlign = if (isRtl) PdfBoxAlign.RIGHT else PdfBoxAlign.LEFT

        paint.textSize = 9.2f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.color = Color.rgb(13, 148, 136)
        drawBoxText(
            c = canvas,
            paint = paint,
            textPaint = textPaint,
            text = lctx.getString(R.string.pdf_weekly_off_days_fmt, statementCounts.weeklyOffDays),
            boxLeftX = primarySlotX,
            baselineY = y + 16f,
            boxWidth = halfColW,
            isRtl = isRtl,
            visualAlign = slotAlign
        )

        paint.color = Color.rgb(126, 34, 206)
        drawBoxText(
            c = canvas,
            paint = paint,
            textPaint = textPaint,
            text = lctx.getString(R.string.pdf_holiday_days_fmt, statementCounts.holidayOffDays),
            boxLeftX = secondarySlotX,
            baselineY = y + 16f,
            boxWidth = halfColW,
            isRtl = isRtl,
            visualAlign = slotAlign
        )

        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        paint.color = COLOR_TEXT_MUTED
        drawBoxText(
            c = canvas,
            paint = paint,
            textPaint = textPaint,
            text = lctx.getString(R.string.pdf_leave_days_fmt, statementCounts.leaveDays, ""),
            boxLeftX = primarySlotX,
            baselineY = y + 33f,
            boxWidth = halfColW,
            isRtl = isRtl,
            visualAlign = slotAlign
        )
        drawBoxText(
            c = canvas,
            paint = paint,
            textPaint = textPaint,
            text = lctx.getString(R.string.pdf_absent_days_fmt, statementCounts.absentDays, ""),
            boxLeftX = secondarySlotX,
            baselineY = y + 33f,
            boxWidth = halfColW,
            isRtl = isRtl,
            visualAlign = slotAlign
        )

        if (hasWorkedHolidays) {
            paint.color = COLOR_EMERALD_POSITIVE
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            drawBoxText(
                c = canvas,
                paint = paint,
                textPaint = textPaint,
                text = lctx.getString(R.string.pdf_holiday_duty_days_fmt, statementCounts.holidayDutyDays),
                boxLeftX = marginX + 10f,
                baselineY = y + 50f,
                boxWidth = tableWidth - 20f,
                isRtl = isRtl,
                visualAlign = slotAlign
            )
        }
        y += summaryCardH + 14f

        // =========================================================================
        // TABLE 1: DAILY OVERTIME & SHIFT STATEMENT (1st -> End of Month)
        // =========================================================================
        val otCols = listOf(
            Triple(lctx.getString(R.string.pdf_col_date), 76f, PdfBoxAlign.LEFT),
            Triple(lctx.getString(R.string.pdf_col_shift_allowances), 252f, PdfBoxAlign.LEFT),
            Triple(lctx.getString(R.string.pdf_col_ot_hours), 85f, PdfBoxAlign.RIGHT),
            Triple(lctx.getString(R.string.pdf_col_amount), 110f, PdfBoxAlign.RIGHT)
        )

        drawSectionHeading(lctx.getString(R.string.pdf_ot_statement_title))
        drawColumnHeaderRow(otCols)

        val currentCalYm = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
        val isRunningMonth = selectedMonth >= currentCalYm
        val nightLabel = lctx.getString(R.string.night_bill_label)
        val tiffinLabel = lctx.getString(R.string.tiffin_bill_label)

        var computedOtHoursSum = 0.0
        var computedOtAmountSum = 0.0

        if (sortedOt.isEmpty()) {
            drawEmptyStatementRow(lctx.getString(R.string.pdf_no_ot_entries))
        } else {
            sortedOt.forEachIndexed { index, record ->
                val isAbsent = record.shiftType == "ABSENT"
                val isLeaveOrOff = record.shiftType == "LEAVE" || record.shiftType == "WEEKLY_OFF"
                val isZeroOtHoliday = OtCalendarHelper.isPdfUnworkedHoliday(record)
                val noteTrimmed = record.note.trim()
                val noteLayout = if (noteTrimmed.isNotEmpty()) {
                    buildStaticLayout(
                        text = noteTrimmed,
                        width = 240f,
                        textSize = 7.8f,
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL),
                        align = PdfBoxAlign.LEFT,
                        maxLines = 1
                    )
                } else null

                val rowH = if (noteLayout != null) 34f else 23f
                ensureSpace(rowH) { drawColumnHeaderRow(otCols) }

                paint.style = Paint.Style.FILL
                paint.color = if (index % 2 == 0) Color.WHITE else COLOR_ZEBRA_ALT
                canvas.drawRect(marginX, y, marginX + tableWidth, y + rowH, paint)

                // Compute column X bounds cleanly for LTR or RTL
                val colWidths = if (isRtl) listOf(110f, 85f, 252f, 76f) else listOf(76f, 252f, 85f, 110f)
                val x0 = marginX
                val x1 = x0 + colWidths[0]
                val x2 = x1 + colWidths[1]
                val x3 = x2 + colWidths[2]

                val dateX = if (isRtl) x3 else x0
                val shiftX = if (isRtl) x2 else x1
                val hoursX = if (isRtl) x1 else x2
                val amtX = if (isRtl) x0 else x3

                // 1. Date cell
                paint.color = COLOR_TEXT_PRIMARY
                paint.textSize = 8.8f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                drawBoxText(
                    c = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    text = formatStatementShortDate(record.date, resolvedTag),
                    boxLeftX = dateX + 6f,
                    baselineY = y + 14.5f,
                    boxWidth = 64f,
                    isRtl = isRtl,
                    visualAlign = if (isRtl) PdfBoxAlign.RIGHT else PdfBoxAlign.LEFT
                )

                // 2. Shift & Allowance Badges cell
                val shiftText = resolveShiftLabel(lctx, record.shiftType, record.otHours)
                paint.color = when {
                    isAbsent -> COLOR_DEDUCTION_TEXT
                    record.shiftType == "WEEKLY_OFF" -> Color.rgb(13, 148, 136)
                    record.shiftType == "HOLIDAY" -> Color.rgb(126, 34, 206)
                    record.shiftType == "NIGHT" -> Color.rgb(29, 78, 216)
                    else -> COLOR_TEXT_PRIMARY
                }
                paint.textSize = 8.8f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                val shiftDisplayW = 104f
                val shiftBoxX = if (isRtl) shiftX + 140f else shiftX + 6f
                drawBoxText(
                    c = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    text = shiftText,
                    boxLeftX = shiftBoxX,
                    baselineY = y + 14.5f,
                    boxWidth = shiftDisplayW,
                    isRtl = isRtl,
                    visualAlign = if (isRtl) PdfBoxAlign.RIGHT else PdfBoxAlign.LEFT
                )

                val pillsStartX = if (isRtl) shiftX + 6f else shiftX + 6f + minOf(paint.measureText(shiftText) + 8f, shiftDisplayW)
                var pillCursorX = pillsStartX
                if (record.hasNightBill) {
                    pillCursorX += drawBadgePill(nightLabel, pillCursorX, y + 4.5f, COLOR_NIGHT_PILL_BG, COLOR_NIGHT_PILL_TEXT)
                }
                if (record.hasTiffinBill) {
                    drawBadgePill(tiffinLabel, pillCursorX, y + 4.5f, COLOR_TIFFIN_PILL_BG, COLOR_TIFFIN_PILL_TEXT)
                }

                if (noteLayout != null) {
                    drawStaticLayoutAt(noteLayout, shiftX + 6f, y + 19.5f, COLOR_TEXT_MUTED)
                }

                // 3. OT Hours & 4. Amount cells
                val rate = if (isRunningMonth) {
                    summary.hourlyOtRate
                } else {
                    if (record.hourlyRateSnapshot > 0.0) record.hourlyRateSnapshot else summary.hourlyOtRate
                }
                val rowOtAmount = if (isAbsent || ((isLeaveOrOff || isZeroOtHoliday) && record.otHours <= 0.0)) {
                    0.0
                } else if (rate > 0.0) {
                    record.otHours * rate
                } else {
                    record.calculatedAmount
                }

                if (!isAbsent && !isLeaveOrOff && !isZeroOtHoliday) {
                    computedOtHoursSum += record.otHours
                    computedOtAmountSum += rowOtAmount
                } else if (isLeaveOrOff && record.otHours > 0.0) {
                    computedOtHoursSum += record.otHours
                    computedOtAmountSum += rowOtAmount
                }

                val hoursStr = if (isAbsent || ((isLeaveOrOff || isZeroOtHoliday) && record.otHours <= 0.0)) {
                    "-"
                } else {
                    lctx.getString(
                        R.string.pdf_hrs_short_fmt,
                        LaborLawCalculator.formatNumber(record.otHours, isBnDigits, 1)
                    )
                }

                paint.color = COLOR_TEXT_PRIMARY
                paint.textSize = 8.8f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                drawBoxText(
                    c = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    text = hoursStr,
                    boxLeftX = hoursX + 6f,
                    baselineY = y + 14.5f,
                    boxWidth = 73f,
                    isRtl = isRtl,
                    visualAlign = if (isRtl) PdfBoxAlign.LEFT else PdfBoxAlign.RIGHT
                )

                val amtStr: String
                val amtColor: Int
                val amtBold: Boolean
                if (isAbsent) {
                    if (summary.dailyAbsentRate > 0.0) {
                        amtStr = String.format(Locale.US, "- Tk %.2f", summary.dailyAbsentRate)
                        amtColor = COLOR_DEDUCTION_TEXT
                        amtBold = true
                    } else {
                        amtStr = "-"
                        amtColor = COLOR_TEXT_MUTED
                        amtBold = false
                    }
                } else if (rowOtAmount > 0.0) {
                    amtStr = String.format(Locale.US, "Tk %.2f", rowOtAmount)
                    amtColor = COLOR_EMERALD_POSITIVE
                    amtBold = true
                } else {
                    amtStr = "-"
                    amtColor = COLOR_TEXT_MUTED
                    amtBold = false
                }

                paint.color = amtColor
                paint.textSize = 8.8f
                paint.typeface = Typeface.create(Typeface.DEFAULT, if (amtBold) Typeface.BOLD else Typeface.NORMAL)
                drawBoxText(
                    c = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    text = amtStr,
                    boxLeftX = amtX + 6f,
                    baselineY = y + 14.5f,
                    boxWidth = 98f,
                    isRtl = isRtl,
                    visualAlign = if (isRtl) PdfBoxAlign.LEFT else PdfBoxAlign.RIGHT
                )

                // Hairline bottom divider
                paint.color = COLOR_ROW_BORDER
                paint.strokeWidth = 0.7f
                canvas.drawLine(marginX, y + rowH, marginX + tableWidth, y + rowH, paint)
                y += rowH
            }
        }

        // OT Table Total Summary Row
        val otTotalH = 25f
        ensureSpace(otTotalH)
        paint.style = Paint.Style.FILL
        paint.color = COLOR_TOTAL_BG
        canvas.drawRect(marginX, y, marginX + tableWidth, y + otTotalH, paint)
        paint.color = COLOR_TOTAL_BORDER
        paint.strokeWidth = 1f
        canvas.drawLine(marginX, y, marginX + tableWidth, y, paint)
        canvas.drawLine(marginX, y + otTotalH, marginX + tableWidth, y + otTotalH, paint)

        val displayTotalOtHours = if (summary.totalOtHours > 0.0) summary.totalOtHours else computedOtHoursSum
        val displayTotalOtAmount = if (summary.totalOtAmount > 0.0) summary.totalOtAmount else computedOtAmountSum
        val nightCountStr = LaborLawCalculator.formatNumber(summary.nightBillCount.toDouble(), isBnDigits, 0)
        val tiffinCountStr = LaborLawCalculator.formatNumber(summary.tiffinBillCount.toDouble(), isBnDigits, 0)
        val otSummaryLabel = lctx.getString(R.string.pdf_total_ot_summary_fmt, nightCountStr, tiffinCountStr)
        val otSummaryHours = lctx.getString(
            R.string.pdf_hrs_short_fmt,
            LaborLawCalculator.formatNumber(displayTotalOtHours, isBnDigits, 1)
        )
        val otSummaryAmt = String.format(Locale.US, "Tk %.2f", displayTotalOtAmount)

        paint.color = COLOR_TOTAL_TEXT
        paint.textSize = 9f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        if (isRtl) {
            drawBoxText(canvas, paint, textPaint, otSummaryAmt, marginX + 6f, y + 16f, 98f, isRtl, PdfBoxAlign.LEFT)
            drawBoxText(canvas, paint, textPaint, otSummaryHours, marginX + 110f + 6f, y + 16f, 73f, isRtl, PdfBoxAlign.LEFT)
            drawBoxText(canvas, paint, textPaint, otSummaryLabel, marginX + 195f + 6f, y + 16f, 316f, isRtl, PdfBoxAlign.RIGHT)
        } else {
            drawBoxText(canvas, paint, textPaint, otSummaryLabel, marginX + 6f, y + 16f, 316f, isRtl, PdfBoxAlign.LEFT)
            drawBoxText(canvas, paint, textPaint, otSummaryHours, marginX + 328f + 6f, y + 16f, 73f, isRtl, PdfBoxAlign.RIGHT)
            drawBoxText(canvas, paint, textPaint, otSummaryAmt, marginX + 413f + 6f, y + 16f, 98f, isRtl, PdfBoxAlign.RIGHT)
        }
        y += otTotalH + 18f

        // =========================================================================
        // TABLE 2: PIECE-RATE WORK STATEMENT (1st -> End of Month)
        // =========================================================================
        val pieceCols = listOf(
            Triple(lctx.getString(R.string.pdf_col_date), 74f, PdfBoxAlign.LEFT),
            Triple(lctx.getString(R.string.pdf_col_work_item), 215f, PdfBoxAlign.LEFT),
            Triple(lctx.getString(R.string.pdf_col_pieces), 66f, PdfBoxAlign.RIGHT),
            Triple(lctx.getString(R.string.pdf_col_rate), 72f, PdfBoxAlign.RIGHT),
            Triple(lctx.getString(R.string.pdf_col_amount), 96f, PdfBoxAlign.RIGHT)
        )

        drawSectionHeading(lctx.getString(R.string.pdf_piece_statement_title))
        drawColumnHeaderRow(pieceCols)

        var totalPiecesCount = 0
        var totalPieceEarnings = 0.0

        if (sortedPiece.isEmpty()) {
            drawEmptyStatementRow(lctx.getString(R.string.pdf_no_piece_entries))
        } else {
            sortedPiece.forEachIndexed { index, piece ->
                totalPiecesCount += piece.pieceCount
                totalPieceEarnings += piece.totalAmount

                val workText = if (piece.note.isNotBlank()) {
                    "${piece.itemName} (${piece.note.trim()})"
                } else {
                    piece.itemName
                }
                val itemLayout = buildStaticLayout(
                    text = workText,
                    width = 203f,
                    textSize = 8.8f,
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD),
                    align = PdfBoxAlign.LEFT,
                    maxLines = 2
                )
                val rowH = max(23f, itemLayout.height + 11f)
                ensureSpace(rowH) { drawColumnHeaderRow(pieceCols) }

                paint.style = Paint.Style.FILL
                paint.color = if (index % 2 == 0) Color.WHITE else COLOR_ZEBRA_ALT
                canvas.drawRect(marginX, y, marginX + tableWidth, y + rowH, paint)

                val colWidths = if (isRtl) listOf(96f, 72f, 66f, 215f, 74f) else listOf(74f, 215f, 66f, 72f, 96f)
                val x0 = marginX
                val x1 = x0 + colWidths[0]
                val x2 = x1 + colWidths[1]
                val x3 = x2 + colWidths[2]
                val x4 = x3 + colWidths[3]

                val dateX = if (isRtl) x4 else x0
                val itemX = if (isRtl) x3 else x1
                val pcsX = if (isRtl) x2 else x2
                val rateX = if (isRtl) x1 else x3
                val amtX = if (isRtl) x0 else x4

                // Date
                paint.color = COLOR_TEXT_PRIMARY
                paint.textSize = 8.8f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                drawBoxText(
                    c = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    text = formatStatementShortDate(piece.date, resolvedTag),
                    boxLeftX = dateX + 6f,
                    baselineY = y + 14.5f,
                    boxWidth = 62f,
                    isRtl = isRtl,
                    visualAlign = if (isRtl) PdfBoxAlign.RIGHT else PdfBoxAlign.LEFT
                )

                // Work / Item Name (wrapped cleanly)
                drawStaticLayoutAt(itemLayout, itemX + 6f, y + 5.5f, COLOR_TEXT_PRIMARY)

                // Pieces
                paint.color = COLOR_TEXT_PRIMARY
                paint.textSize = 8.8f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                drawBoxText(
                    c = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    text = LaborLawCalculator.formatNumber(piece.pieceCount.toDouble(), isBnDigits, 0),
                    boxLeftX = pcsX + 4f,
                    baselineY = y + 14.5f,
                    boxWidth = 58f,
                    isRtl = isRtl,
                    visualAlign = if (isRtl) PdfBoxAlign.LEFT else PdfBoxAlign.RIGHT
                )

                // Rate per piece
                drawBoxText(
                    c = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    text = String.format(Locale.US, "Tk %.2f", piece.ratePerPiece),
                    boxLeftX = rateX + 4f,
                    baselineY = y + 14.5f,
                    boxWidth = 64f,
                    isRtl = isRtl,
                    visualAlign = if (isRtl) PdfBoxAlign.LEFT else PdfBoxAlign.RIGHT
                )

                // Total amount
                paint.color = COLOR_EMERALD_POSITIVE
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                drawBoxText(
                    c = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    text = String.format(Locale.US, "Tk %.2f", piece.totalAmount),
                    boxLeftX = amtX + 4f,
                    baselineY = y + 14.5f,
                    boxWidth = 86f,
                    isRtl = isRtl,
                    visualAlign = if (isRtl) PdfBoxAlign.LEFT else PdfBoxAlign.RIGHT
                )

                paint.color = COLOR_ROW_BORDER
                paint.strokeWidth = 0.7f
                canvas.drawLine(marginX, y + rowH, marginX + tableWidth, y + rowH, paint)
                y += rowH
            }
        }

        // Piece-Rate Total Row
        val pieceTotalH = 25f
        ensureSpace(pieceTotalH)
        paint.style = Paint.Style.FILL
        paint.color = COLOR_TOTAL_BG
        canvas.drawRect(marginX, y, marginX + tableWidth, y + pieceTotalH, paint)
        paint.color = COLOR_TOTAL_BORDER
        paint.strokeWidth = 1f
        canvas.drawLine(marginX, y, marginX + tableWidth, y, paint)
        canvas.drawLine(marginX, y + pieceTotalH, marginX + tableWidth, y + pieceTotalH, paint)

        val pieceLabel = lctx.getString(R.string.pdf_total_piece_summary)
        val totalPiecesStr = lctx.getString(
            R.string.pdf_pcs_short_fmt,
            LaborLawCalculator.formatNumber(totalPiecesCount.toDouble(), isBnDigits, 0)
        )
        val totalPieceAmtStr = String.format(Locale.US, "Tk %.2f", totalPieceEarnings)

        paint.color = COLOR_TOTAL_TEXT
        paint.textSize = 9f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        if (isRtl) {
            drawBoxText(canvas, paint, textPaint, totalPieceAmtStr, marginX + 4f, y + 16f, 88f, isRtl, PdfBoxAlign.LEFT)
            drawBoxText(canvas, paint, textPaint, totalPiecesStr, marginX + 100f, y + 16f, 128f, isRtl, PdfBoxAlign.LEFT)
            drawBoxText(canvas, paint, textPaint, pieceLabel, marginX + 234f, y + 16f, 283f, isRtl, PdfBoxAlign.RIGHT)
        } else {
            drawBoxText(canvas, paint, textPaint, pieceLabel, marginX + 6f, y + 16f, 277f, isRtl, PdfBoxAlign.LEFT)
            drawBoxText(canvas, paint, textPaint, totalPiecesStr, marginX + 289f, y + 16f, 92f, isRtl, PdfBoxAlign.RIGHT)
            drawBoxText(canvas, paint, textPaint, totalPieceAmtStr, marginX + 390f, y + 16f, 127f, isRtl, PdfBoxAlign.RIGHT)
        }
        y += pieceTotalH + 18f

        // =========================================================================
        // TABLE 3: ADVANCE & APON BAZAR TRANSACTIONS (1st -> End of Month)
        // =========================================================================
        if (sortedDeductions.isNotEmpty()) {
            val dedCols = listOf(
                Triple(lctx.getString(R.string.pdf_col_date), 76f, PdfBoxAlign.LEFT),
                Triple(lctx.getString(R.string.pdf_col_type), 104f, PdfBoxAlign.LEFT),
                Triple(lctx.getString(R.string.pdf_col_description), 233f, PdfBoxAlign.LEFT),
                Triple(lctx.getString(R.string.pdf_col_deduction), 110f, PdfBoxAlign.RIGHT)
            )

            drawSectionHeading(lctx.getString(R.string.pdf_deduction_statement_title))
            drawColumnHeaderRow(dedCols)

            var totalDeductionsAmt = 0.0
            sortedDeductions.forEachIndexed { index, ded ->
                totalDeductionsAmt += abs(ded.amount)
                val descText = ded.description.ifBlank { "-" }
                val descLayout = buildStaticLayout(
                    text = descText,
                    width = 221f,
                    textSize = 8.6f,
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL),
                    align = PdfBoxAlign.LEFT,
                    maxLines = 2
                )
                val rowH = max(23f, descLayout.height + 11f)
                ensureSpace(rowH) { drawColumnHeaderRow(dedCols) }

                paint.style = Paint.Style.FILL
                paint.color = if (index % 2 == 0) Color.WHITE else COLOR_ZEBRA_ALT
                canvas.drawRect(marginX, y, marginX + tableWidth, y + rowH, paint)

                val colWidths = if (isRtl) listOf(110f, 233f, 104f, 76f) else listOf(76f, 104f, 233f, 110f)
                val x0 = marginX
                val x1 = x0 + colWidths[0]
                val x2 = x1 + colWidths[1]
                val x3 = x2 + colWidths[2]

                val dateX = if (isRtl) x3 else x0
                val typeX = if (isRtl) x2 else x1
                val descX = if (isRtl) x1 else x2
                val amtX = if (isRtl) x0 else x3

                // Date
                paint.color = COLOR_TEXT_PRIMARY
                paint.textSize = 8.8f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                drawBoxText(
                    c = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    text = formatStatementShortDate(ded.date, resolvedTag),
                    boxLeftX = dateX + 6f,
                    baselineY = y + 14.5f,
                    boxWidth = 64f,
                    isRtl = isRtl,
                    visualAlign = if (isRtl) PdfBoxAlign.RIGHT else PdfBoxAlign.LEFT
                )

                // Type
                val typeLabel = if (ded.type.equals("APON_BAZAR", ignoreCase = true)) {
                    lctx.getString(R.string.pdf_type_apon_bazar)
                } else {
                    lctx.getString(R.string.pdf_type_advance)
                }
                paint.color = COLOR_DEDUCTION_TEXT
                paint.textSize = 8.8f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                drawBoxText(
                    c = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    text = typeLabel,
                    boxLeftX = typeX + 6f,
                    baselineY = y + 14.5f,
                    boxWidth = 92f,
                    isRtl = isRtl,
                    visualAlign = if (isRtl) PdfBoxAlign.RIGHT else PdfBoxAlign.LEFT
                )

                // Description
                drawStaticLayoutAt(descLayout, descX + 6f, y + 5.5f, COLOR_TEXT_MUTED)

                // Deduction amount
                paint.color = COLOR_DEDUCTION_TEXT
                paint.textSize = 8.8f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                drawBoxText(
                    c = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    text = String.format(Locale.US, "- Tk %.2f", abs(ded.amount)),
                    boxLeftX = amtX + 6f,
                    baselineY = y + 14.5f,
                    boxWidth = 98f,
                    isRtl = isRtl,
                    visualAlign = if (isRtl) PdfBoxAlign.LEFT else PdfBoxAlign.RIGHT
                )

                paint.color = COLOR_ROW_BORDER
                paint.strokeWidth = 0.7f
                canvas.drawLine(marginX, y + rowH, marginX + tableWidth, y + rowH, paint)
                y += rowH
            }

            // Deduction Total Row
            val dedTotalH = 25f
            ensureSpace(dedTotalH)
            paint.style = Paint.Style.FILL
            paint.color = COLOR_DEDUCTION_TOTAL_BG
            canvas.drawRect(marginX, y, marginX + tableWidth, y + dedTotalH, paint)
            paint.color = COLOR_DEDUCTION_TEXT
            paint.strokeWidth = 1f
            canvas.drawLine(marginX, y, marginX + tableWidth, y, paint)
            canvas.drawLine(marginX, y + dedTotalH, marginX + tableWidth, y + dedTotalH, paint)

            val dedSummaryLabel = lctx.getString(R.string.pdf_total_deduction_summary)
            val dedTotalStr = String.format(Locale.US, "- Tk %.2f", totalDeductionsAmt)
            paint.color = COLOR_DEDUCTION_TEXT
            paint.textSize = 9f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            if (isRtl) {
                drawBoxText(canvas, paint, textPaint, dedTotalStr, marginX + 6f, y + 16f, 110f, isRtl, PdfBoxAlign.LEFT)
                drawBoxText(canvas, paint, textPaint, dedSummaryLabel, marginX + 122f, y + 16f, 395f, isRtl, PdfBoxAlign.RIGHT)
            } else {
                drawBoxText(canvas, paint, textPaint, dedSummaryLabel, marginX + 6f, y + 16f, 395f, isRtl, PdfBoxAlign.LEFT)
                drawBoxText(canvas, paint, textPaint, dedTotalStr, marginX + 407f, y + 16f, 110f, isRtl, PdfBoxAlign.RIGHT)
            }
            y += dedTotalH
        }

        // Finish last statement page
        drawFooterWithPage(canvas, paint, textPaint, lctx, pageWidth, pageHeight, currentPageNumber, isRtl)
        session.endPage()
        return currentPageNumber
    }

    internal fun formatStatementShortDate(dateStr: String, resolvedTag: String): String {
        return try {
            val inSdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val parsed = inSdf.parse(dateStr.trim()) ?: return dateStr
            val outSdf = SimpleDateFormat("dd MMM", LanguageManager.localeForTag(resolvedTag))
            val formatted = outSdf.format(parsed)
            if (resolvedTag == "bn") {
                LaborLawCalculator.toBengaliDigits(formatted)
            } else {
                LaborLawCalculator.toEnglishDigits(formatted)
            }
        } catch (_: Exception) {
            dateStr
        }
    }

    internal fun resolveShiftLabel(lctx: Context, shiftCode: String, otHours: Double = 0.0): String {
        val resId = when (shiftCode.uppercase(Locale.US)) {
            "DAY" -> R.string.shift_day
            "NIGHT" -> R.string.shift_night
            "HOLIDAY" -> if (otHours > 0.0) R.string.pdf_shift_holiday_ot_duty else R.string.shift_holiday
            "WEEKLY_OFF" -> R.string.shift_weekly_off
            "LEAVE" -> R.string.shift_leave
            "ABSENT" -> R.string.shift_absent
            else -> R.string.shift_regular
        }
        return lctx.getString(resId)
    }
}
