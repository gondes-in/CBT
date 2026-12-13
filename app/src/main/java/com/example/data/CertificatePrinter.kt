package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import com.example.R
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CertificatePayload(
    val namaSiswa: String,
    val asalMadrasah: String,
    val mapel: String,
    val judulUjian: String,
    val predikat: String,
    val nilaiText: String,
    val skemaText: String,
    val tanggalMillis: Long = System.currentTimeMillis(),
)

object CertificatePrinter {

    fun printCertificate(context: Context, payload: CertificatePayload): Result<Unit> {
        return runCatching {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                ?: throw IllegalStateException("Layanan cetak PDF tidak tersedia pada perangkat ini.")
            val safeName = payload.namaSiswa.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24)
            val jobName = "Sertifikat_TSAMACO_$safeName"
            val logoBmp = runCatching {
                BitmapFactory.decodeResource(context.resources, R.drawable.logo_mts_amtsilati)
            }.getOrNull()

            val adapter = CertificatePrintAdapter(
                context = context.applicationContext,
                payload = payload,
                logoBitmap = logoBmp,
            )
            val attrs = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4.asLandscape())
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()
            printManager.print(jobName, adapter, attrs)
        }
    }

    private class CertificatePrintAdapter(
        private val context: Context,
        private val payload: CertificatePayload,
        private val logoBitmap: Bitmap?,
    ) : PrintDocumentAdapter() {

        private var pdfDocument: PrintedPdfDocument? = null

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?,
        ) {
            pdfDocument = PrintedPdfDocument(context, newAttributes)
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            val safeName = payload.namaSiswa.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24)
            val info = PrintDocumentInfo.Builder("sertifikat_$safeName.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(1)
                .build()
            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback,
        ) {
            val doc = pdfDocument
            if (doc == null) {
                callback.onWriteFailed("Dokumen sertifikat belum siap.")
                return
            }
            try {
                val page = doc.startPage(0)
                if (cancellationSignal?.isCanceled == true) {
                    doc.close()
                    callback.onWriteCancelled()
                    return
                }
                drawCertificate(page.canvas, payload, logoBitmap)
                doc.finishPage(page)
                FileOutputStream(destination.fileDescriptor).use { out ->
                    doc.writeTo(out)
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.message ?: "Gagal menulis PDF sertifikat.")
            } finally {
                doc.close()
                pdfDocument = null
            }
        }

        override fun onFinish() {
            pdfDocument?.close()
            pdfDocument = null
        }
    }

    private fun drawCertificate(canvas: Canvas, p: CertificatePayload, logo: Bitmap?) {
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val cx = w / 2f

        // Warm parchment paper background
        canvas.drawColor(Color.rgb(252, 251, 246))

        // Outer emerald frame
        val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.rgb(4, 120, 87)
            strokeWidth = 6f
        }
        canvas.drawRect(24f, 24f, w - 24f, h - 24f, outerPaint)

        // Inner gold accent frame
        val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.rgb(180, 83, 9)
            strokeWidth = 2f
        }
        canvas.drawRect(36f, 36f, w - 36f, h - 36f, goldPaint)

        // Subtle watermark band
        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(18, 4, 120, 87)
            style = Paint.Style.FILL
        }
        canvas.drawRect(38f, 38f, w - 38f, 152f, headerBgPaint)

        // Logo centered near top-left of header or top center
        if (logo != null) {
            val logoSize = 72f
            val dest = RectF(cx - logoSize / 2f, 48f, cx + logoSize / 2f, 48f + logoSize)
            canvas.drawBitmap(logo, Rect(0, 0, logo.width, logo.height), dest, null)
        }

        val orgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(4, 120, 87)
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("YAYASAN PENDIDIKAN ISLAM • MTs AMTSILATI BANGSRI JEPARA", cx, 140f, orgPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(17, 24, 39)
            textSize = 28f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("SERTIFIKAT PENGHARGAAN", cx, 190f, titlePaint)

        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(180, 83, 9)
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("KOMPETISI CBT TSAMACO • ${p.judulUjian.uppercase()}", cx, 212f, subtitlePaint)

        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(75, 85, 99)
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Dengan bangga sertifikat ini diberikan kepada:", cx, 248f, bodyPaint)

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(4, 90, 65)
            textSize = 30f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(p.namaSiswa, cx, 290f, namePaint)

        val madrasahText = p.asalMadrasah.trim().ifBlank { "Peserta CBT TSAMACO" }
        val madrasahPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(55, 65, 81)
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Asal Madrasah: $madrasahText", cx, 316f, madrasahPaint)

        // Divider line under recipient
        canvas.drawLine(cx - 210f, 332f, cx + 210f, 332f, goldPaint)

        // Predikat / Juara Pill Box
        val pillRect = RectF(cx - 180f, 348f, cx + 180f, 386f)
        val pillFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(209, 250, 229)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(pillRect, 8f, 8f, pillFill)
        canvas.drawRoundRect(pillRect, 8f, 8f, outerPaint.apply { strokeWidth = 1.5f })

        val predikatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(6, 78, 59)
            textSize = 16f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("${p.predikat.uppercase()} • MAPEL ${p.mapel.uppercase()}", cx, 372f, predikatPaint)

        val scoreDetail = "Capaian Nilai: ${p.nilaiText} (${p.skemaText})"
        canvas.drawText(scoreDetail, cx, 412f, bodyPaint)

        // Signatures & Date Footer
        val dateStr = SimpleDateFormat("dd MMMM yyyy", Locale.forLanguageTag("id-ID")).format(Date(p.tanggalMillis))
        val sigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(31, 41, 55)
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val sigBold = Paint(sigPaint).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        val leftX = w * 0.25f
        val rightX = w * 0.75f
        canvas.drawText("Bangsri - Jepara, $dateStr", rightX, 456f, sigPaint)
        canvas.drawText("Kepala MTs Amtsilati Bangsri", leftX, 474f, sigPaint)
        canvas.drawText("Ketua Panitia / Pengawas CBT", rightX, 474f, sigPaint)

        canvas.drawText("_________________________", leftX, 524f, sigBold)
        canvas.drawText("Panitia TSAMACO", rightX, 524f, sigBold)
    }
}
