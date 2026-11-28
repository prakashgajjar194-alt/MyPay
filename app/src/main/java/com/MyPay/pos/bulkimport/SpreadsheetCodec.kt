package com.MyPay.pos.bulkimport

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Pure-Kotlin zero-dependency Excel (.xlsx OOXML) + RFC-4180 CSV + Manual Entry codec.
 * Protects against XXE and zip-bomb payloads while supporting all 13 template columns (A..M).
 */
object SpreadsheetCodec {

    private const val MAX_ZIP_ENTRIES = 64
    private const val MAX_ENTRY_BYTES = 12 * 1024 * 1024 // 12 MB per XML entry
    private const val MAX_TOTAL_BYTES = 24 * 1024 * 1024 // 24 MB total decompressed
    private const val MAX_ROWS = 10_000

    val TEMPLATE_HEADERS: List<String> = listOf(
        "Item Category",   // A (0)
        "Item Name",       // B (1)
        "Item Code / SKU", // C (2)
        "Barcode",         // D (3)
        "HSN Code",        // E (4)
        "GST Rate",        // F (5)
        "Primary Unit",    // G (6)
        "Secondary Unit",  // H (7)
        "Purchase Price",  // I (8)
        "Selling Price",   // J (9)
        "Opening Stock",   // K (10)
        "Minimum Stock",   // L (11)
        "Description"      // M (12)
    )

    val SAMPLE_ROWS: List<List<String>> = listOf(
        listOf("કરિયાણું", "ખાંડ 1kg (Sugar)", "SKU-1001", "8901001001001", "1701", "5", "kg", "g", "38", "44", "50", "10", "Refined crystal sugar 1kg pack"),
        listOf("તેલ", "સીંગતેલ 1 લિટર (Groundnut Oil)", "SKU-1002", "8901001001002", "1508", "5", "Ltr", "ml", "140", "165", "25", "5", "Cold pressed groundnut oil"),
        listOf("મસાલા", "હળદર પાવડર 200g (Turmeric)", "SKU-1003", "8901001001003", "0910", "5", "Pkt", "Box", "42", "58", "30", "6", "Pure Haldi powder"),
        listOf("Organic Snacks", "Roasted Makhana 100g", "SKU-1004", "8901001001004", "2008", "12", "Pkt", "", "85", "120", "15", "4", "Light salted lotus seeds")
    )

    /**
     * Generates realistic sample rows whose Column A ("Item Category") strictly uses
     * genuine Item Categories (built-in + Superadmin-published [globalItemCategories]) for [shopType]
     * — NEVER placing the Shop Type itself in column A.
     */
    fun sampleRowsForShopType(
        shopType: String,
        globalItemCategories: List<com.MyPay.pos.data.model.GlobalShopItemCategory> = emptyList()
    ): List<List<String>> {
        val itemCats = com.MyPay.pos.data.model.ShopCategoryCatalog.defaultItemCategoriesForShopType(
            shopType = shopType,
            globalItemCategories = globalItemCategories
        )
        val matchedGlobalCats = com.MyPay.pos.data.model.ShopCategoryCatalog.globalItemCategoryNamesForShopType(
            shopType = shopType,
            globalItemCategories = globalItemCategories
        )
        val c0 = itemCats.getOrElse(0) { "દૈનિક વપરાશ" }
        val c1 = itemCats.getOrElse(1) { c0 }
        val c2 = itemCats.getOrElse(2) { c0 }
        val s = shopType.trim().lowercase(Locale.ROOT)
        val baseRows = when {
            s.contains("grocery") || s.contains("kirana") || s.contains("કરિયાણું") || s.contains("પ્રોવિઝન") -> listOf(
                listOf(c0, "ખાંડ 1kg (Sugar)", "SKU-1001", "8901001001001", "1701", "5", "kg", "g", "38", "44", "50", "10", "Refined crystal sugar 1kg pack"),
                listOf(c1, "સીંગતેલ 1 લિટર (Groundnut Oil)", "SKU-1002", "8901001001002", "1508", "5", "Ltr", "ml", "140", "165", "25", "5", "Cold pressed groundnut oil"),
                listOf(itemCats.getOrElse(3) { c2 }, "હળદર પાવડર 200g (Turmeric)", "SKU-1003", "8901001001003", "0910", "5", "Pkt", "Box", "42", "58", "30", "6", "Pure Haldi powder")
            )
            s.contains("દવા") || s.contains("મેડિકલ") || s.contains("medical") || s.contains("pharma") -> listOf(
                listOf(c0, "Paracetamol 500mg Strip", "MED-1001", "8902001001001", "3004", "12", "Strip", "Box", "18", "28", "40", "10", "10 tablets fever & pain relief"),
                listOf(c1, "Cough Relief Syrup 100ml", "MED-1002", "8902001001002", "3004", "12", "Bottle", "", "65", "95", "20", "5", "Soothing cough syrup"),
                listOf(c2, "Antiseptic Bandage Roll", "MED-1003", "8902001001003", "3005", "12", "Pkt", "", "25", "40", "30", "5", "First aid cotton bandage")
            )
            s.contains("કપડાં") || s.contains("સાડી") || s.contains("garment") || s.contains("cloth") -> listOf(
                listOf(c0, "Cotton Formal Shirt", "GAR-1001", "8903001001001", "6205", "5", "Pcs", "", "420", "650", "20", "4", "Full sleeve cotton shirt"),
                listOf(c1, "Designer Printed Saree", "GAR-1002", "8903001001002", "5407", "5", "Pcs", "", "680", "990", "15", "3", "Festive soft silk saree"),
                listOf(c2, "Denim Casual Jeans", "GAR-1003", "8903001001003", "6203", "12", "Pcs", "", "650", "1050", "18", "4", "Stretch fit denim")
            )
            s.contains("મોબાઇલ") || s.contains("મોબાઈલ") || s.contains("mobile") -> listOf(
                listOf(c0, "Fast USB-C Charger 33W", "MOB-1001", "8904001001001", "8504", "18", "Pcs", "", "320", "550", "25", "5", "33W Type-C adapter"),
                listOf(c1, "9D Tempered Glass Guard", "MOB-1002", "8904001001002", "7007", "18", "Pcs", "", "35", "120", "60", "10", "Edge-to-edge screen protector"),
                listOf(c2, "Bluetooth TWS Earbuds", "MOB-1003", "8904001001003", "8518", "18", "Box", "", "550", "899", "12", "3", "Wireless stereo earbuds")
            )
            s.contains("ઇલેક્ટ્રોનિક્સ") || s.contains("ઈલેક્ટ્રોનિક્સ") || s.contains("electronic") -> listOf(
                listOf(c0, "LED Bulb 9W Cool White", "ELC-1001", "8905001001001", "8539", "12", "Pcs", "Box", "55", "95", "50", "10", "Energy saving 9W LED"),
                listOf(c1, "Electric Kettle 1.5L", "ELC-1002", "8905001001002", "8516", "18", "Pcs", "", "520", "799", "10", "2", "Stainless steel electric kettle"),
                listOf(c2, "Bluetooth Mini Speaker", "ELC-1003", "8905001001003", "8518", "18", "Pcs", "", "480", "750", "12", "3", "Portable rechargeable speaker")
            )
            s.contains("શાકભાજી") || s.contains("ફળ") || s.contains("vegetable") || s.contains("fruit") -> listOf(
                listOf(c0, "બટાકા (Potato)", "VEG-1001", "", "0701", "0", "kg", "g", "22", "30", "60", "10", "Fresh farm potatoes"),
                listOf(c0, "ડુંગળી (Onion)", "VEG-1002", "", "0703", "0", "kg", "g", "28", "40", "50", "10", "Fresh red onions"),
                listOf(c1, "સફરજન (Apple)", "VEG-1003", "", "0808", "0", "kg", "g", "110", "150", "25", "5", "Fresh Shimla apples")
            )
            s.contains("સ્ટેશનરી") || s.contains("પુસ્તકો") || s.contains("stationery") -> listOf(
                listOf(c0, "A4 Spiral Notebook 200 Pages", "STN-1001", "8906001001001", "4820", "12", "Pcs", "Dozen", "45", "70", "40", "8", "Ruled student notebook"),
                listOf(c1, "Black & White Photocopy A4", "STN-1002", "", "4911", "12", "Page", "", "1", "2", "500", "50", "Standard A4 xerox"),
                listOf(c2, "A4 Copier Paper Ream 500 Sheets", "STN-1003", "8906001001003", "4802", "12", "Rim", "Box", "210", "275", "20", "4", "75 GSM A4 paper ream")
            )
            s.contains("હાર્ડવેર") || s.contains("કલર") || s.contains("hardware") -> listOf(
                listOf(c0, "PVC Conduit Pipe 1 inch", "HRD-1001", "", "3917", "18", "Pcs", "", "85", "125", "40", "8", "Heavy duty PVC pipe"),
                listOf(c1, "Modular 6A Switch", "HRD-1002", "", "8536", "18", "Pcs", "Box", "28", "48", "100", "20", "ISI certified electric switch"),
                listOf(c2, "Interior Wall Emulsion 1L", "HRD-1003", "", "3209", "18", "Ltr", "", "210", "295", "18", "4", "Washable matte wall paint")
            )
            s.contains("જૂતાં") || s.contains("ચપ્પલ") || s.contains("footwear") -> listOf(
                listOf(c0, "Men Sports Running Shoes", "FTW-1001", "8907001001001", "6404", "12", "Pair", "", "550", "899", "15", "3", "Lightweight mesh running shoes"),
                listOf(c1, "Ladies Comfort Sandals", "FTW-1002", "8907001001002", "6402", "12", "Pair", "", "260", "450", "20", "4", "Daily wear cushioned sandals"),
                listOf(c2, "Kids School Shoes", "FTW-1003", "8907001001003", "6403", "12", "Pair", "", "240", "399", "18", "4", "Black velcro school shoes")
            )
            s.contains("કોસ્મેટિક્સ") || s.contains("cosmetic") -> listOf(
                listOf(c0, "Aloe Vera Face Wash 100ml", "COS-1001", "8908001001001", "3304", "18", "Tube", "", "95", "145", "25", "5", "Gentle daily face wash"),
                listOf(c1, "Herbal Anti-Dandruff Shampoo 200ml", "COS-1002", "8908001001002", "3305", "18", "Bottle", "", "130", "190", "20", "4", "Nourishing herbal shampoo"),
                listOf(c2, "Matte Lip Color", "COS-1003", "8908001001003", "3304", "18", "Pcs", "", "150", "249", "18", "4", "Long stay matte finish")
            )
            s.contains("મીઠાઈ") || s.contains("નાસ્તો") || s.contains("sweet") || s.contains("snack") || s.contains("hotel") -> listOf(
                listOf(c0, "કાજુ કતરી (Kaju Katri)", "SWT-1001", "", "2106", "5", "kg", "g", "680", "920", "15", "3", "Pure cashew sweet"),
                listOf(c1, "ફાફડા ગાંઠિયા (Fafda Gathiya)", "SWT-1002", "", "2106", "5", "kg", "g", "220", "340", "20", "4", "Crispy Gujarati farsan"),
                listOf(c2, "મસાલા છાશ (Masala Chaas)", "SWT-1003", "", "0403", "0", "Glass", "", "10", "20", "50", "10", "Chilled spiced buttermilk")
            )
            matchedGlobalCats.isNotEmpty() -> {
                matchedGlobalCats.take(6).mapIndexed { index, catName ->
                    val num = 1001 + index
                    listOf(
                        catName,
                        "$catName Sample Item ${index + 1}",
                        "SKU-$num",
                        "",
                        "",
                        "5",
                        "Pcs",
                        "",
                        "100",
                        "135",
                        "20",
                        "5",
                        "Sample $catName item"
                    )
                }
            }
            else -> listOf(
                listOf(c0, "ડિશવોશ લિક્વિડ 500ml", "GEN-1001", "8909001001001", "3402", "18", "Bottle", "", "75", "105", "30", "6", "Lemon dishwash gel"),
                listOf(c1, "બાથ સોપ 100g (Bath Soap)", "GEN-1002", "8909001001002", "3401", "18", "Pcs", "Box", "28", "38", "60", "10", "Daily moisturizing soap"),
                listOf(c2, "ફ્લોર ક્લીનર 1 લિટર", "GEN-1003", "8909001001003", "3808", "18", "Bottle", "", "95", "135", "20", "4", "Disinfectant surface cleaner")
            )
        }
        val representedCats = baseRows.mapNotNull { it.firstOrNull()?.trim()?.lowercase(Locale.ROOT) }.toSet()
        val extraGlobalRows = matchedGlobalCats
            .filter { it.trim().lowercase(Locale.ROOT) !in representedCats }
            .take(5)
            .mapIndexed { idx, catName ->
                listOf(
                    catName,
                    "$catName Sample Item ${idx + 1}",
                    "GCAT-${2001 + idx}",
                    "",
                    "",
                    "5",
                    "Pcs",
                    "",
                    "100",
                    "135",
                    "20",
                    "5",
                    "Sample $catName item"
                )
            }
        return baseRows + extraGlobalRows
    }

    fun generateSampleXlsxTemplateForShopType(
        shopType: String,
        globalItemCategories: List<com.MyPay.pos.data.model.GlobalShopItemCategory> = emptyList()
    ): ByteArray {
        return generateSampleXlsxTemplate(
            sampleRows = sampleRowsForShopType(shopType, globalItemCategories)
        )
    }

    fun generateSampleCsvTemplateForShopType(
        shopType: String,
        globalItemCategories: List<com.MyPay.pos.data.model.GlobalShopItemCategory> = emptyList()
    ): String {
        return generateSampleCsvTemplate(
            sampleRows = sampleRowsForShopType(shopType, globalItemCategories)
        )
    }

    // ==================== XLSX TEMPLATE GENERATOR ====================

    fun generateSampleXlsxTemplate(
        sampleRows: List<List<String>> = SAMPLE_ROWS
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            writeZipEntry(
                zos,
                "[Content_Types].xml",
                """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                  <Default Extension="xml" ContentType="application/xml"/>
                  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
                </Types>
                """.trimIndent()
            )
            writeZipEntry(
                zos,
                "_rels/.rels",
                """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                </Relationships>
                """.trimIndent()
            )
            writeZipEntry(
                zos,
                "xl/workbook.xml",
                """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets>
                    <sheet name="BulkItemImport" sheetId="1" r:id="rId1"/>
                  </sheets>
                </workbook>
                """.trimIndent()
            )
            writeZipEntry(
                zos,
                "xl/_rels/workbook.xml.rels",
                """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
                </Relationships>
                """.trimIndent()
            )
            writeZipEntry(
                zos,
                "xl/styles.xml",
                """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <fonts count="2">
                    <font><sz val="11"/><name val="Calibri"/></font>
                    <font><b/><sz val="11"/><name val="Calibri"/></font>
                  </fonts>
                  <fills count="2">
                    <fill><patternFill patternType="none"/></fill>
                    <fill><patternFill patternType="gray125"/></fill>
                  </fills>
                  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
                  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
                  <cellXfs count="2">
                    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
                    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
                  </cellXfs>
                </styleSheet>
                """.trimIndent()
            )
            writeZipEntry(zos, "xl/worksheets/sheet1.xml", buildSheetXml(TEMPLATE_HEADERS, sampleRows))
        }
        return baos.toByteArray()
    }

    fun generateSampleCsvTemplate(sampleRows: List<List<String>> = SAMPLE_ROWS): String {
        val sb = StringBuilder()
        sb.append(TEMPLATE_HEADERS.joinToString(",") { escapeCsvCell(it) }).append("\r\n")
        for (row in sampleRows) {
            sb.append(row.joinToString(",") { escapeCsvCell(neutralizeSpreadsheetFormula(it)) }).append("\r\n")
        }
        return sb.toString()
    }

    /**
     * Generates a valid .xlsx byte array for arbitrary rows (useful for exports & automated tests).
     */
    fun generateXlsxBytes(rows: List<List<String>>): ByteArray {
        return generateSampleXlsxTemplate(sampleRows = rows)
    }

    private fun buildSheetXml(headers: List<String>, rows: List<List<String>>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        // Header row 1 (style s="1" bold)
        sb.append("""<row r="1">""")
        headers.forEachIndexed { colIdx, text ->
            val ref = "${columnIndexToLetters(colIdx)}1"
            sb.append("""<c r="$ref" t="inlineStr" s="1"><is><t>${escapeXml(text)}</t></is></c>""")
        }
        sb.append("</row>")
        // Data rows starting at row 2
        val numericCols = setOf(5, 8, 9, 10, 11) // GST, Purchase, Selling, Opening, Min Stock
        rows.forEachIndexed { idx, cells ->
            val rowNum = idx + 2
            sb.append("""<row r="$rowNum">""")
            for (colIdx in 0 until TEMPLATE_HEADERS.size) {
                val raw = cells.getOrNull(colIdx).orEmpty()
                if (raw.isEmpty()) continue
                val ref = "${columnIndexToLetters(colIdx)}$rowNum"
                val numVal = if (colIdx in numericCols) raw.trim().toDoubleOrNull() else null
                if (numVal != null) {
                    sb.append("""<c r="$ref"><v>$raw</v></c>""")
                } else {
                    val safe = neutralizeSpreadsheetFormula(raw)
                    sb.append("""<c r="$ref" t="inlineStr"><is><t>${escapeXml(safe)}</t></is></c>""")
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    // ==================== XLSX PARSER (XXE & ZIP-BOMB SAFE) ====================

    fun parseXlsx(inputStream: InputStream): List<BulkImportRowInput> {
        var sharedStringsBytes: ByteArray? = null
        var firstSheetBytes: ByteArray? = null
        var sheetPathCandidate = ""
        var entryCount = 0
        var totalRead = 0L

        ZipInputStream(inputStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw IllegalArgumentException("Excel file contains too many entries")
                }
                val name = entry.name.replace('\\', '/').trimStart('/')
                if (!entry.isDirectory && !name.contains("..")) {
                    val isSharedStrings = name.equals("xl/sharedStrings.xml", ignoreCase = true)
                    val isSheet = name.startsWith("xl/worksheets/sheet", ignoreCase = true) &&
                        name.endsWith(".xml", ignoreCase = true)
                    if (isSharedStrings || isSheet) {
                        val bytes = readBoundedBytes(zis, MAX_ENTRY_BYTES)
                        totalRead += bytes.size
                        if (totalRead > MAX_TOTAL_BYTES) {
                            throw IllegalArgumentException("Excel file exceeds safe size limit")
                        }
                        if (isSharedStrings) {
                            sharedStringsBytes = bytes
                        } else if (isSheet) {
                            if (firstSheetBytes == null || name.equals("xl/worksheets/sheet1.xml", ignoreCase = true) ||
                                name < sheetPathCandidate
                            ) {
                                firstSheetBytes = bytes
                                sheetPathCandidate = name
                            }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sheetBytes = firstSheetBytes
            ?: throw IllegalArgumentException("No worksheet found in Excel (.xlsx) file")
        val sharedStrings = sharedStringsBytes?.let { parseSharedStringsXml(it) } ?: emptyList()
        val rawGrid = parseWorksheetXml(sheetBytes, sharedStrings)
        return mapRawGridToInputs(rawGrid)
    }

    private fun parseSharedStringsXml(xmlBytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val parser = createSafeXmlPullParser(xmlBytes)
        var inSi = false
        var inT = false
        val currentText = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (localTagName(parser.name)) {
                        "si" -> {
                            inSi = true
                            currentText.setLength(0)
                        }
                        "t" -> if (inSi) inT = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inSi && inT) currentText.append(parser.text.orEmpty())
                }
                XmlPullParser.END_TAG -> {
                    when (localTagName(parser.name)) {
                        "t" -> inT = false
                        "si" -> {
                            result.add(currentText.toString())
                            inSi = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseWorksheetXml(
        xmlBytes: ByteArray,
        sharedStrings: List<String>
    ): List<Pair<Int, List<String>>> {
        val rows = mutableListOf<Pair<Int, List<String>>>()
        val parser = createSafeXmlPullParser(xmlBytes)

        var currentRowNumber = 0
        val currentCells = mutableMapOf<Int, String>()
        var currentColIdx = -1
        var currentCellType = ""
        var inValue = false
        var inInlineText = false
        val valueBuilder = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (localTagName(parser.name)) {
                        "row" -> {
                            currentCells.clear()
                            val rAttr = parser.getAttributeValue(null, "r")
                            currentRowNumber = rAttr?.toIntOrNull() ?: (rows.size + 1)
                        }
                        "c" -> {
                            val ref = parser.getAttributeValue(null, "r").orEmpty()
                            currentColIdx = if (ref.isNotBlank()) {
                                parseColumnLettersToIndex(ref)
                            } else {
                                (currentCells.keys.maxOrNull() ?: -1) + 1
                            }
                            currentCellType = parser.getAttributeValue(null, "t").orEmpty()
                            valueBuilder.setLength(0)
                            inValue = false
                            inInlineText = false
                        }
                        "v" -> inValue = true
                        "t" -> if (currentCellType == "inlineStr") inInlineText = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inValue || inInlineText) {
                        valueBuilder.append(parser.text.orEmpty())
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (localTagName(parser.name)) {
                        "v" -> inValue = false
                        "t" -> inInlineText = false
                        "c" -> {
                            if (currentColIdx in 0..25) {
                                val rawVal = valueBuilder.toString()
                                val resolved = when (currentCellType) {
                                    "s" -> {
                                        val idx = rawVal.trim().toIntOrNull()
                                        if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                                    }
                                    "b" -> if (rawVal.trim() == "1") "TRUE" else "FALSE"
                                    else -> rawVal
                                }
                                currentCells[currentColIdx] = resolved.trim()
                            }
                            currentColIdx = -1
                            currentCellType = ""
                        }
                        "row" -> {
                            if (currentCells.values.any { it.isNotBlank() }) {
                                val maxCol = maxOf(TEMPLATE_HEADERS.size - 1, currentCells.keys.maxOrNull() ?: 0)
                                val list = List(maxCol + 1) { idx -> currentCells[idx].orEmpty() }
                                rows.add(currentRowNumber to list)
                                if (rows.size > MAX_ROWS + 1) {
                                    throw IllegalArgumentException("Maximum supported rows ($MAX_ROWS) exceeded")
                                }
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    // ==================== CSV & MANUAL PARSERS ====================

    fun parseCsv(inputStream: InputStream): List<BulkImportRowInput> {
        val text = BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8)).use { it.readText() }
        return parseCsvText(text)
    }

    fun parseCsvText(rawText: String): List<BulkImportRowInput> {
        val cleaned = rawText.removePrefix("\uFEFF")
        if (cleaned.isBlank()) return emptyList()
        val parsedLines = parseRfc4180Csv(cleaned)
        val indexed = parsedLines.mapIndexedNotNull { idx, cols ->
            if (cols.any { it.isNotBlank() }) (idx + 1) to cols else null
        }
        return mapRawGridToInputs(indexed)
    }

    /**
     * Parses manual bulk entry lines (supports CSV commas or Excel/Sheets tab-separated paste).
     */
    fun parseManualBulkText(rawText: String): List<BulkImportRowInput> {
        val cleaned = rawText.removePrefix("\uFEFF").trim()
        if (cleaned.isBlank()) return emptyList()
        val usesTabs = cleaned.lineSequence().firstOrNull { it.isNotBlank() }?.contains('\t') == true
        return if (usesTabs) {
            val grid = cleaned.lines().mapIndexedNotNull { idx, line ->
                if (line.isBlank()) null else (idx + 1) to line.split('\t').map { it.trim() }
            }
            mapRawGridToInputs(grid)
        } else {
            parseCsvText(cleaned)
        }
    }

    private fun parseRfc4180Csv(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = text.length
        while (i < len) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < len && text[i + 1] == '"') {
                        cell.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    cell.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(cell.toString().trim())
                        cell.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < len && text[i + 1] == '\n') i++
                        currentRow.add(cell.toString().trim())
                        cell.setLength(0)
                        rows.add(currentRow.toList())
                        currentRow.clear()
                    }
                    '\n' -> {
                        currentRow.add(cell.toString().trim())
                        cell.setLength(0)
                        rows.add(currentRow.toList())
                        currentRow.clear()
                    }
                    else -> cell.append(ch)
                }
            }
            i++
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cell.toString().trim())
            rows.add(currentRow.toList())
        }
        return rows
    }

    // ==================== HEADER DETECTION & COLUMN MAPPING ====================

    private fun mapRawGridToInputs(grid: List<Pair<Int, List<String>>>): List<BulkImportRowInput> {
        if (grid.isEmpty()) return emptyList()
        val firstRow = grid.first().second
        val headerMap = detectHeaderColumnMap(firstRow)
        val dataRows = if (headerMap != null) grid.drop(1) else grid

        return dataRows.flatMap { (rowNum, cols) ->
            if (cols.none { it.isNotBlank() }) return@flatMap emptyList()
            fun col(canonicalIndex: Int): String {
                val mappedIdx = headerMap?.get(canonicalIndex) ?: canonicalIndex
                return cols.getOrNull(mappedIdx)?.trim().orEmpty()
            }
            val baseRow = BulkImportRowInput(
                rowNumber = rowNum,
                categoryName = col(0),
                itemName = col(1),
                itemCode = col(2),
                barcode = col(3),
                hsnCode = col(4),
                gstRateRaw = col(5),
                primaryUnit = col(6),
                secondaryUnit = col(7),
                purchasePriceRaw = col(8),
                sellingPriceRaw = col(9),
                openingStockRaw = col(10),
                minStockRaw = col(11),
                description = col(12)
            )
            com.MyPay.pos.ui.components.MultiPackVariantCatalog.expandSpreadsheetRow(baseRow)
        }
    }

    private fun detectHeaderColumnMap(firstRow: List<String>): Map<Int, Int>? {
        val map = mutableMapOf<Int, Int>()
        firstRow.forEachIndexed { idx, rawHeader ->
            val h = rawHeader.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()
            val canonical = when (h) {
                "item category", "itemcategory", "sub category", "subcategory", "category name", "category", "cat", "categoryname" -> 0
                "item name", "product name", "name", "item", "itemname", "product" -> 1
                "item code sku", "item code", "sku", "code", "itemcode" -> 2
                "barcode", "bar code", "ean", "upc" -> 3
                "hsn code", "hsn", "hsn sac", "sac", "hsncode" -> 4
                "gst rate", "gst", "gst percent", "tax", "tax rate", "gstrate" -> 5
                "primary unit", "unit", "uom", "base unit", "primaryunit" -> 6
                "secondary unit", "alt unit", "sub unit", "secondaryunit" -> 7
                "purchase price", "cost price", "cost", "buy price", "purchase rate", "purchaseprice" -> 8
                "selling price", "sell price", "mrp", "sale price", "rate", "sellingprice" -> 9
                "opening stock", "stock", "qty", "quantity", "opening qty", "openingstock" -> 10
                "minimum stock", "min stock", "min stock alert", "reorder level", "minimumstock" -> 11
                "description", "desc", "notes", "remark", "details" -> 12
                else -> -1
            }
            if (canonical >= 0 && canonical !in map) {
                map[canonical] = idx
            }
        }
        // Require at least 2 recognized header columns (e.g., Category Name + Item Name) to treat row 1 as header
        return if (map.size >= 2) map else null
    }

    // ==================== HELPERS ====================

    private fun createSafeXmlPullParser(xmlBytes: ByteArray): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false
        runCatching { factory.setFeature("http://xmlpull.org/v1/doc/features.html#process-docdecl", false) }
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        return parser
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("Excel worksheet entry exceeds safe size limit")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun writeZipEntry(zos: ZipOutputStream, path: String, content: String) {
        zos.putNextEntry(ZipEntry(path))
        zos.write(content.toByteArray(StandardCharsets.UTF_8))
        zos.closeEntry()
    }

    private fun localTagName(name: String?): String {
        val raw = name.orEmpty()
        val colon = raw.lastIndexOf(':')
        return if (colon >= 0) raw.substring(colon + 1) else raw
    }

    private fun parseColumnLettersToIndex(cellRef: String): Int {
        var col = 0
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return (col - 1).coerceAtLeast(0)
    }

    private fun columnIndexToLetters(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun escapeXml(raw: String): String = buildString(raw.length + 8) {
        for (ch in raw) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    private fun escapeCsvCell(raw: String): String {
        val needsQuotes = raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
        return if (needsQuotes) "\"${raw.replace("\"", "\"\"")}\"" else raw
    }

    private fun neutralizeSpreadsheetFormula(raw: String): String {
        val trimmed = raw.trimStart()
        return if (trimmed.startsWith("=") || trimmed.startsWith("+") || trimmed.startsWith("-") || trimmed.startsWith("@")) {
            "'$raw"
        } else {
            raw
        }
    }
}
