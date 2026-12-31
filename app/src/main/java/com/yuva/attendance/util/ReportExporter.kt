package com.yuva.attendance.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.yuva.attendance.data.model.AttendanceRecord
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ReportExporter {

    private fun stamp(): String = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())

    private fun csvEscape(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return if (clean.contains(',') || clean.contains('"') || clean.contains('\n')) "\"$clean\"" else clean
    }

    private fun xmlEscape(value: String): String =
        value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

    private fun writeToDownloads(
        context: Context,
        fileName: String,
        mimeType: String,
        writer: (OutputStream) -> Unit
    ): String {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/YUVA")
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return "Could not create export file."
                context.contentResolver.openOutputStream(uri)?.use(writer)
                "Saved to Downloads/YUVA/$fileName"
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                val file = File(dir, fileName)
                FileOutputStream(file).use(writer)
                "Saved to ${file.name}"
            }
        } catch (e: Exception) {
            "Export failed: ${e.message ?: "unknown error"}"
        }
    }

    fun exportCsv(context: Context, title: String, records: List<AttendanceRecord>): String {
        val fileName = "YUVA_${title.replace(" ", "_")}_${stamp()}.csv"
        return writeToDownloads(context, fileName, "text/csv") { out ->
            out.bufferedWriter().use { w ->
                w.write("Employee Code,Name,Date,Check-In,Check-Out,Status,Location,Minutes\n")
                records.forEach { r ->
                    w.write(
                        listOf(
                            csvEscape(r.employeeCode),
                            csvEscape(r.employeeName),
                            csvEscape(r.dateKey),
                            csvEscape(r.checkInTime),
                            csvEscape(r.checkOutTime),
                            csvEscape(r.status),
                            csvEscape(r.location),
                            r.workingMinutes.toString()
                        ).joinToString(",") + "\n"
                    )
                }
            }
        }
    }

    fun exportPdf(context: Context, title: String, records: List<AttendanceRecord>): String {
        val fileName = "YUVA_${title.replace(" ", "_")}_${stamp()}.pdf"
        return writeToDownloads(context, fileName, "application/pdf") { out ->
            val pdf = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            val titlePaint = Paint().apply { color = Color.rgb(75, 58, 196); textSize = 18f; isFakeBoldText = true }
            val headerPaint = Paint().apply { color = Color.BLACK; textSize = 10f; isFakeBoldText = true }
            val bodyPaint = Paint().apply { color = Color.DKGRAY; textSize = 9f }

            var pageNum = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas = page.canvas
            var y = 48f

            fun drawHeader() {
                canvas.drawText("YUVA Attendance Report — $title", 32f, y, titlePaint)
                y += 18f
                canvas.drawText("Generated: ${SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault()).format(Date())}   Records: ${records.size}", 32f, y, bodyPaint)
                y += 22f
                canvas.drawText("Code", 32f, y, headerPaint)
                canvas.drawText("Name", 96f, y, headerPaint)
                canvas.drawText("Date", 230f, y, headerPaint)
                canvas.drawText("In", 310f, y, headerPaint)
                canvas.drawText("Out", 365f, y, headerPaint)
                canvas.drawText("Status", 420f, y, headerPaint)
                canvas.drawText("Site", 490f, y, headerPaint)
                y += 14f
            }

            drawHeader()
            records.forEach { r ->
                if (y > pageHeight - 40f) {
                    pdf.finishPage(page)
                    pageNum++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = 48f
                    drawHeader()
                }
                canvas.drawText(r.employeeCode.take(10), 32f, y, bodyPaint)
                canvas.drawText(r.employeeName.take(22), 96f, y, bodyPaint)
                canvas.drawText(r.dateKey, 230f, y, bodyPaint)
                canvas.drawText(r.checkInTime, 310f, y, bodyPaint)
                canvas.drawText(r.checkOutTime.ifBlank { "-" }, 365f, y, bodyPaint)
                canvas.drawText(r.status, 420f, y, bodyPaint)
                canvas.drawText(r.location.take(14), 490f, y, bodyPaint)
                y += 14f
            }
            pdf.finishPage(page)
            pdf.writeTo(out)
            pdf.close()
        }
    }

    /** Generates a genuine OpenXML .xlsx spreadsheet using pure JDK ZipOutputStream (zero heavy POI bloat). */
    fun exportXlsx(context: Context, title: String, records: List<AttendanceRecord>): String {
        val fileName = "YUVA_${title.replace(" ", "_")}_${stamp()}.xlsx"
        val headers = listOf("Employee Code", "Name", "Date", "Check-In", "Check-Out", "Status", "Location", "Working Minutes")
        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            append("""<row r="1">""")
            headers.forEachIndexed { col, h ->
                val ref = "${('A' + col)}1"
                append("""<c r="$ref" t="inlineStr"><is><t>${xmlEscape(h)}</t></is></c>""")
            }
            append("</row>")
            records.forEachIndexed { idx, r ->
                val rowNum = idx + 2
                val values = listOf(
                    r.employeeCode, r.employeeName, r.dateKey, r.checkInTime,
                    r.checkOutTime, r.status, r.location, r.workingMinutes.toString()
                )
                append("""<row r="$rowNum">""")
                values.forEachIndexed { col, v ->
                    val ref = "${('A' + col)}$rowNum"
                    append("""<c r="$ref" t="inlineStr"><is><t>${xmlEscape(v)}</t></is></c>""")
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>""".trimIndent()
        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>""".trimIndent()
        val workbook = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="Attendance" sheetId="1" r:id="rId1"/></sheets>
</workbook>""".trimIndent()
        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>""".trimIndent()

        return writeToDownloads(
            context,
            fileName,
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        ) { out ->
            ZipOutputStream(out).use { zip ->
                fun put(name: String, content: String) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(content.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
                put("[Content_Types].xml", contentTypes)
                put("_rels/.rels", rels)
                put("xl/workbook.xml", workbook)
                put("xl/_rels/workbook.xml.rels", workbookRels)
                put("xl/worksheets/sheet1.xml", sheetXml)
            }
        }
    }
}
