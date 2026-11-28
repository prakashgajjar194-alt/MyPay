package com.MyPay.pos.security

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import com.MyPay.pos.data.model.BillItemsCodec
import com.MyPay.pos.data.model.BillingUnitCatalog
import com.MyPay.pos.data.model.GstTaxCatalog
import com.MyPay.pos.data.model.MerchantProfile
import com.MyPay.pos.data.model.TransactionTaxRecord
import com.MyPay.pos.ui.localization.EnglishFormatters
import com.MyPay.pos.ui.localization.toEnglishDigits
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PairedBluetoothPrinter(
    val name: String,
    val address: String
)

object BluetoothThermalPrinterHelper {
    private const val PREFS_NAME = "mypay_bt_printer_prefs"
    private const val KEY_PRINTER_NAME = "printer_name"
    private const val KEY_PRINTER_ADDR = "printer_address"
    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    fun getSavedPrinter(context: Context): PairedBluetoothPrinter? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val addr = prefs.getString(KEY_PRINTER_ADDR, "").orEmpty().trim()
        val name = prefs.getString(KEY_PRINTER_NAME, "").orEmpty().trim()
        return if (addr.isNotBlank()) {
            PairedBluetoothPrinter(name = name.ifBlank { "Bluetooth Printer" }, address = addr)
        } else null
    }

    fun savePrinter(context: Context, printer: PairedBluetoothPrinter?) {
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        if (printer == null) {
            editor.remove(KEY_PRINTER_NAME).remove(KEY_PRINTER_ADDR)
        } else {
            editor.putString(KEY_PRINTER_NAME, printer.name)
                .putString(KEY_PRINTER_ADDR, printer.address)
        }
        editor.apply()
    }

    @SuppressLint("MissingPermission")
    fun listPairedDevices(context: Context): List<PairedBluetoothPrinter> {
        if (!AppPermissionsManager.hasBluetoothConnectPermission(context)) return emptyList()
        return runCatching {
            val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = btManager?.adapter ?: return emptyList()
            if (!adapter.isEnabled) return emptyList()
            adapter.bondedDevices
                .orEmpty()
                .map { dev ->
                    PairedBluetoothPrinter(
                        name = dev.name?.trim().orEmpty().ifBlank { "Bluetooth Device" },
                        address = dev.address.orEmpty()
                    )
                }
                .filter { it.address.isNotBlank() }
                .sortedBy { it.name.lowercase(Locale.ENGLISH) }
        }.getOrDefault(emptyList())
    }

    /**
     * Builds authentic ESC/POS 58mm (32-char) thermal receipt bytes.
     * Strictly respects business-banner privacy rule (never prints merchantProfile.storeName).
     */
    fun buildEscPosThermalBytes(
        invoiceNo: String,
        dateText: String,
        merchantProfile: MerchantProfile,
        customerName: String,
        customerPhone: String,
        customerGstin: String,
        taxRecord: TransactionTaxRecord,
        totalAmount: Double,
        isUdhar: Boolean,
        footerNote: String
    ): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeCmd(vararg bytes: Int) {
            bytes.forEach { out.write(it) }
        }
        fun writeLine(text: String) {
            val ascii = text.toEnglishDigits()
                .replace("₹", "Rs.")
                .replace("•", "-")
            out.write((ascii + "\n").toByteArray(StandardCharsets.UTF_8))
        }
        fun divider() = writeLine("--------------------------------")

        // ESC @ : Initialize printer
        writeCmd(0x1B, 0x40)
        // Center align + Bold ON
        writeCmd(0x1B, 0x61, 0x01)
        writeCmd(0x1B, 0x45, 0x01)
        writeLine("TAX INVOICE")
        writeCmd(0x1B, 0x45, 0x00)

        if (merchantProfile.shopAddress.isNotBlank()) {
            writeLine(merchantProfile.shopAddress.trim().uppercase(Locale.ENGLISH).take(32))
        }
        if (merchantProfile.mobileNumber.isNotBlank()) {
            writeLine("PHONE: ${merchantProfile.mobileNumber.trim()}")
        }
        if (merchantProfile.gstNumber.isNotBlank()) {
            writeLine("GSTIN: ${merchantProfile.gstNumber.trim().uppercase(Locale.ENGLISH)}")
        }

        // Left align
        writeCmd(0x1B, 0x61, 0x00)
        divider()
        writeLine("BILL AND SHIP TO")
        writeLine(customerName.trim().take(32))
        if (customerPhone.isNotBlank()) writeLine("Phone: ${customerPhone.trim()}")
        if (customerGstin.isNotBlank()) writeLine("GSTIN: ${customerGstin.trim()}")

        divider()
        writeCmd(0x1B, 0x61, 0x01)
        writeLine("Sale Bill")
        writeLine("Invoice No.$invoiceNo")
        writeLine("Date: $dateText")

        writeCmd(0x1B, 0x61, 0x00)
        divider()
        writeLine(String.format(Locale.ENGLISH, "%-14s %7s %9s", "Item", "Qty", "Amount"))
        divider()

        taxRecord.itemLines.forEach { line ->
            val nameCol = line.name.toEnglishDigits().take(14)
            val qtyCol = BillingUnitCatalog.formatCompactPrintQtyWithUnit(line.quantity, line.unit)
                .toEnglishDigits()
                .take(7)
            val amtCol = EnglishFormatters.format("%.0f", line.lineTotalWithTax).take(9)
            writeLine(String.format(Locale.ENGLISH, "%-14s %7s %9s", nameCol, qtyCol, amtCol))
            if (line.gstPercent > 0.0) {
                writeLine("  GST ${GstTaxCatalog.formatRate(line.gstPercent)}")
            }
        }

        divider()
        if (taxRecord.totalGstAmount > 0.0) {
            if (taxRecord.isInterState) {
                writeLine("IGST: Rs.${BillItemsCodec.formatNumber(taxRecord.igstAmount)}")
            } else {
                writeLine("CGST: Rs.${BillItemsCodec.formatNumber(taxRecord.cgstAmount)}")
                writeLine("SGST: Rs.${BillItemsCodec.formatNumber(taxRecord.sgstAmount)}")
            }
        }

        writeCmd(0x1B, 0x45, 0x01)
        val totalStr = EnglishFormatters.format("%.0f", totalAmount)
        writeLine(String.format(Locale.ENGLISH, "%-18s %13s", "NET AMOUNT", "Rs.$totalStr"))
        writeCmd(0x1B, 0x45, 0x00)
        writeLine(if (isUdhar) "STATUS: UDHAR (DUE Rs.$totalStr)" else "STATUS: PAID (BAL 0.00)")
        divider()

        writeCmd(0x1B, 0x61, 0x01)
        if (footerNote.isNotBlank()) {
            writeLine(footerNote.trim().take(32))
        }
        writeLine("")
        writeLine("")
        writeLine("")
        // Partial paper cut (ignored gracefully by printers without cutter)
        writeCmd(0x1D, 0x56, 0x41, 0x10)
        return out.toByteArray()
    }

    @SuppressLint("MissingPermission")
    suspend fun sendBytesToSavedPrinter(
        context: Context,
        escPosBytes: ByteArray
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!AppPermissionsManager.hasBluetoothConnectPermission(context)) {
            return@withContext Result.failure(SecurityException("Bluetooth permission not granted"))
        }
        val saved = getSavedPrinter(context)
            ?: return@withContext Result.failure(IllegalStateException("No Bluetooth printer selected"))

        runCatching {
            val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = btManager?.adapter ?: error("Bluetooth unavailable")
            if (!adapter.isEnabled) error("Bluetooth is turned off")
            val device = adapter.getRemoteDevice(saved.address)
            val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            socket.use { sock ->
                sock.connect()
                sock.outputStream.use { os ->
                    os.write(escPosBytes)
                    os.flush()
                }
            }
            saved.name
        }
    }
}
