package com.example.orthodoxapp.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import com.example.orthodoxapp.data.model.Expense
import com.example.orthodoxapp.data.model.Income
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.*

object ReportExportUtility {

    fun exportToPdf(context: Context, income: List<Income>, expenses: List<Expense>, title: String) {
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4 Size
        val page = pdfDocument.startPage(pageInfo)
        val canvas: Canvas = page.canvas
        val paint = Paint()

        // Header
        paint.textSize = 20f
        paint.isFakeBoldText = true
        canvas.drawText("Ethiopian Orthodox Tewahedo Church", 50f, 50f, paint)

        paint.textSize = 16f
        canvas.drawText(title, 50f, 80f, paint)

        paint.textSize = 12f
        paint.isFakeBoldText = false
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        canvas.drawText("Generated on: ${dateFmt.format(Date())}", 50f, 100f, paint)

        // Summary
        val totalIncome = income.sumOf { it.amount.toDouble() }
        val totalExpense = expenses.sumOf { it.amount.toDouble() }
        canvas.drawText("Total Income: ETB ${String.format(Locale.getDefault(), "%,.2f", totalIncome)}", 50f, 140f, paint)
        canvas.drawText("Total Expenses: ETB ${String.format(Locale.getDefault(), "%,.2f", totalExpense)}", 50f, 160f, paint)
        canvas.drawText("Net Balance: ETB ${String.format(Locale.getDefault(), "%,.2f", totalIncome - totalExpense)}", 50f, 180f, paint)

        // Table Header
        paint.isFakeBoldText = true
        canvas.drawText("Transactions (${income.size} Income, ${expenses.size} Expense)", 50f, 220f, paint)
        canvas.drawLine(50f, 225f, 545f, 225f, paint)

        var y = 250f
        paint.isFakeBoldText = false

        (income + expenses).forEach { record ->
            if (y > 800f) return@forEach
            val desc = if (record is Income) "${record.source} (${record.status})" else "${(record as Expense).category} (${record.status})"
            val amount = if (record is Income) "+${record.amount}" else "-${(record as Expense).amount}"
            canvas.drawText(desc.take(45), 50f, y, paint)
            canvas.drawText(amount, 440f, y, paint)
            y += 20f
        }

        pdfDocument.finishPage(page)

        val fileName = "Church_Report_${System.currentTimeMillis()}.pdf"
        try {
            val savedLocation = saveToDownloads(context, fileName, "application/pdf") { out ->
                pdfDocument.writeTo(out)
            }
            Toast.makeText(context, "PDF saved: $savedLocation", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Failed to export PDF: ${e.message}", Toast.LENGTH_LONG).show()
        } finally {
            pdfDocument.close()
        }
    }

    fun exportReceiptToPdf(
        context: Context,
        partyLabel: String,
        partyValue: String,
        amountEtb: java.math.BigDecimal,
        category: String,
        paymentMethod: String,
        reference: String,
        status: String,
        dateMillis: Long
    ) {
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas = page.canvas
        val paint = Paint()

        paint.textSize = 20f
        paint.isFakeBoldText = true
        canvas.drawText("Ethiopian Orthodox Tewahedo Church", 50f, 60f, paint)
        paint.textSize = 15f
        canvas.drawText("Official Transaction Receipt", 50f, 88f, paint)

        paint.textSize = 12f
        paint.isFakeBoldText = false
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(dateMillis))
        val lines = listOf(
            "Reference: $reference",
            "Status: $status",
            "$partyLabel: $partyValue",
            "Category: $category",
            "Payment Method: $paymentMethod",
            "Amount: ETB ${String.format(Locale.getDefault(), "%,.2f", amountEtb)}",
            "Date: $dateStr"
        )
        var y = 135f
        lines.forEach { line ->
            canvas.drawText(line, 50f, y, paint)
            y += 24f
        }
        pdfDocument.finishPage(page)

        val safeRef = reference.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val fileName = "Receipt_${safeRef}_${System.currentTimeMillis()}.pdf"
        try {
            val savedLocation = saveToDownloads(context, fileName, "application/pdf") { out ->
                pdfDocument.writeTo(out)
            }
            Toast.makeText(context, "Receipt PDF saved: $savedLocation", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Failed to export receipt PDF: ${e.message}", Toast.LENGTH_LONG).show()
        } finally {
            pdfDocument.close()
        }
    }

    fun exportToExcel(context: Context, income: List<Income>, expenses: List<Expense>, title: String) {
        val fileName = "Church_Report_${System.currentTimeMillis()}.csv"
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        val csvContent = buildString {
            appendLine("Ethiopian Orthodox Tewahedo Church - Financial Report")
            appendLine("Report Type:,\"${title.replace("\"", "'")}\"")
            appendLine("Generated At:,${dateFmt.format(Date())}")
            appendLine()
            appendLine("TYPE,CATEGORY_OR_SOURCE,AMOUNT,STATUS,DATE")

            income.forEach {
                val safeSource = it.source.replace(",", " ").replace("\n", " ")
                appendLine("INCOME,$safeSource,${it.amount},${it.status},${dateFmt.format(Date(it.date))}")
            }
            expenses.forEach {
                val safeCat = it.category.replace(",", " ").replace("\n", " ")
                appendLine("EXPENSE,$safeCat,${it.amount},${it.status},${dateFmt.format(Date(it.date))}")
            }
        }

        try {
            val savedLocation = saveToDownloads(context, fileName, "text/csv") { out ->
                out.write(csvContent.toByteArray(Charsets.UTF_8))
            }
            Toast.makeText(context, "Excel (CSV) saved: $savedLocation", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Failed to export Excel: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun saveToDownloads(
        context: Context,
        fileName: String,
        mimeType: String,
        writer: (OutputStream) -> Unit
    ): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create file in Downloads")
            try {
                resolver.openOutputStream(uri)?.use(writer)
                    ?: throw IllegalStateException("Could not open Downloads output stream")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                return "Downloads/$fileName"
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!downloadsDir.exists()) downloadsDir.mkdirs()
            val target = File(downloadsDir, fileName)
            return try {
                FileOutputStream(target).use(writer)
                "Downloads/$fileName"
            } catch (_: Exception) {
                val fallbackDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
                if (!fallbackDir.exists()) fallbackDir.mkdirs()
                val fallback = File(fallbackDir, fileName)
                FileOutputStream(fallback).use(writer)
                fallback.absolutePath
            }
        }
    }
}
