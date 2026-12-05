package rw.mworozi.mobile.data

// One member as an Excel file made like the association's import template (GET /admin/association/import/template),
// so the live server's import (POST /admin/association/import/check, then /import) can add a single member typed on
// the phone, with the same checks as a file. The workbook is the smallest valid .xlsx: one sheet of inline strings in
// an uncompressed ZIP, built here so the app needs no spreadsheet library on Android or iOS.

/** The template's columns, in its order; the server checks the first eight names and reads the rest by position. */
val MEMBER_TEMPLATE_COLUMNS: List<String> = listOf(
    "First name *",
    "Last name *",
    "Phone number *",
    "National ID *",
    "District *",
    "Sector *",
    "Cell *",
    "Actor type *",
    "Village",
    "Farm or business name",
    "Sex",
    "Date of birth",
    "Farm type",
    "Email *",
)

/** One member, as the template's columns; empty text for a value not given. */
data class MemberRow(
    val firstName: String,
    val lastName: String,
    val phone: String,
    val nationalId: String,
    val district: String,
    val sector: String,
    val cell: String,
    val actorType: String,
    val village: String = "",
    val farmName: String = "",
    /** Female or Male. */
    val sex: String = "",
    /** DD/MM/YYYY, as the template asks. */
    val dateOfBirth: String = "",
    /** Breeding or Fattening (piggery); Broilers or Layers (poultry). */
    val farmType: String = "",
    val email: String,
) {
    fun cells(): List<String> = listOf(
        firstName, lastName, phone, nationalId, district, sector, cell, actorType, village, farmName, sex, dateOfBirth,
        farmType, email,
    ).map { it.trim() }
}

/** "1990-03-14" → "14/03/1990"; any other text as it is (the server says what is wrong with it). */
fun templateDate(isoOrTyped: String): String {
    val text = isoOrTyped.trim()
    val iso = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})$""").matchEntire(text) ?: return text
    val (year, month, day) = iso.destructured
    return "${day.padStart(2, '0')}/${month.padStart(2, '0')}/$year"
}

/** The .xlsx bytes of the header row and [rows]. */
fun memberWorkbook(rows: List<MemberRow>): ByteArray {
    val sheet = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        (listOf(MEMBER_TEMPLATE_COLUMNS) + rows.map { it.cells() }).forEachIndexed { r, cells ->
            append("""<row r="${r + 1}">""")
            cells.forEachIndexed { c, value ->
                if (value.isNotEmpty()) {
                    append("""<c r="${columnName(c)}${r + 1}" t="inlineStr"><is><t xml:space="preserve">""")
                    append(xmlEscape(value))
                    append("</t></is></c>")
                }
            }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }
    val files = listOf(
        "[Content_Types].xml" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>""",
        "_rels/.rels" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""",
        "xl/workbook.xml" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Members" sheetId="1" r:id="rId1"/></sheets></workbook>""",
        "xl/_rels/workbook.xml.rels" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""",
        "xl/worksheets/sheet1.xml" to sheet,
    )
    return storedZip(files.map { (name, text) -> name to text.encodeToByteArray() })
}

/** 0 → A, 25 → Z, 26 → AA. */
private fun columnName(index: Int): String {
    var n = index + 1
    val out = StringBuilder()
    while (n > 0) {
        val rem = (n - 1) % 26
        out.insert(0, 'A' + rem)
        n = (n - 1) / 26
    }
    return out.toString()
}

private fun xmlEscape(text: String): String = buildString {
    text.forEach { ch ->
        when {
            ch == '&' -> append("&amp;")
            ch == '<' -> append("&lt;")
            ch == '>' -> append("&gt;")
            ch == '"' -> append("&quot;")
            // Control characters are not allowed in XML 1.0; tabs and new lines are.
            ch < ' ' && ch != '\t' && ch != '\n' && ch != '\r' -> Unit
            else -> append(ch)
        }
    }
}

// ---------- an uncompressed ZIP ----------

/** A ZIP archive of [files] (name to bytes), stored without compression, as every .xlsx reader accepts. */
internal fun storedZip(files: List<Pair<String, ByteArray>>): ByteArray {
    val out = ByteSink()
    val central = ByteSink()
    files.forEach { (name, data) ->
        val nameBytes = name.encodeToByteArray()
        val crc = crc32(data)
        val offset = out.size
        // Local file header
        out.int32(0x04034b50); out.int16(20); out.int16(0x0800); out.int16(0); out.int16(0); out.int16(0x21)
        out.int32(crc); out.int32(data.size); out.int32(data.size); out.int16(nameBytes.size); out.int16(0)
        out.bytes(nameBytes); out.bytes(data)
        // Central directory entry
        central.int32(0x02014b50); central.int16(20); central.int16(20); central.int16(0x0800); central.int16(0)
        central.int16(0); central.int16(0x21); central.int32(crc); central.int32(data.size); central.int32(data.size)
        central.int16(nameBytes.size); central.int16(0); central.int16(0); central.int16(0); central.int16(0)
        central.int32(0); central.int32(offset); central.bytes(nameBytes)
    }
    val centralOffset = out.size
    val centralBytes = central.toByteArray()
    out.bytes(centralBytes)
    // End of central directory
    out.int32(0x06054b50); out.int16(0); out.int16(0); out.int16(files.size); out.int16(files.size)
    out.int32(centralBytes.size); out.int32(centralOffset); out.int16(0)
    return out.toByteArray()
}

private class ByteSink {
    private var buffer = ByteArray(1024)
    var size = 0
        private set

    private fun ensure(extra: Int) {
        if (size + extra > buffer.size) buffer = buffer.copyOf(maxOf(buffer.size * 2, size + extra))
    }

    fun byte(value: Int) {
        ensure(1)
        buffer[size++] = value.toByte()
    }

    fun int16(value: Int) {
        byte(value and 0xFF); byte((value ushr 8) and 0xFF)
    }

    fun int32(value: Int) {
        int16(value and 0xFFFF); int16((value ushr 16) and 0xFFFF)
    }

    fun bytes(data: ByteArray) {
        ensure(data.size)
        data.copyInto(buffer, size)
        size += data.size
    }

    fun toByteArray(): ByteArray = buffer.copyOf(size)
}

private val CRC_TABLE: IntArray = IntArray(256) { n ->
    var c = n
    repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }
    c
}

/** The CRC-32 a ZIP entry carries. */
internal fun crc32(data: ByteArray): Int {
    var crc = -1
    data.forEach { b -> crc = CRC_TABLE[(crc xor b.toInt()) and 0xFF] xor (crc ushr 8) }
    return crc.inv()
}
