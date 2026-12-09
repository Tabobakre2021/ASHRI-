package com.example.data.repository

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Base64
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.R
import com.example.data.entity.PrinterFormat
import com.example.data.entity.ReturnRecordEntity
import com.example.data.entity.SaleInvoiceEntity
import com.example.data.entity.SaleItemEntity
import com.example.data.entity.StoreSettingsEntity
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ExportPrintUtils {
    fun loadOfficialLogoDataUri(context: Context): String? = runCatching {
        context.resources.openRawResource(R.drawable.ashri_official_logo).use { stream ->
            val bytes = stream.readBytes()
            "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        }
    }.getOrNull()
    fun formatCurrency(amount: Double, currencyCode: String = "SDG"): String {
        val formatter = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 2
        }
        return "${formatter.format(amount)} $currencyCode"
    }

    fun formatDateTime(epochMs: Long, pattern: String = "dd/MM/yyyy HH:mm"): String {
        return SimpleDateFormat(pattern, Locale.US).format(Date(epochMs))
    }

    fun formatDate(epochMs: Long, pattern: String = "dd/MM/yyyy"): String {
        return SimpleDateFormat(pattern, Locale.US).format(Date(epochMs))
    }

    fun buildSaleInvoiceHtml(
        invoice: SaleInvoiceEntity,
        items: List<SaleItemEntity>,
        settings: StoreSettingsEntity,
        format: PrinterFormat = settings.printerFormat,
        logoDataUri: String? = null
    ): String {
        val widthCss = when (format) {
            PrinterFormat.THERMAL_58MM -> "58mm"
            PrinterFormat.THERMAL_80MM -> "80mm"
            PrinterFormat.A4 -> "210mm"
        }
        val fontSize = when (format) {
            PrinterFormat.THERMAL_58MM -> "11px"
            PrinterFormat.THERMAL_80MM -> "12px"
            PrinterFormat.A4 -> "14px"
        }
        val rows = items.joinToString("") { item ->
            """
            <tr>
              <td>${escapeHtml(item.productName)}</td>
              <td style="text-align:center;">${item.quantity}</td>
              <td style="text-align:left;">${formatCurrency(item.unitPrice, settings.currencyCode)}</td>
              <td style="text-align:left;">${formatCurrency(item.lineTotal, settings.currencyCode)}</td>
            </tr>
            """.trimIndent()
        }
        return """
            <!DOCTYPE html>
            <html dir="rtl" lang="ar">
            <head>
              <meta charset="UTF-8" />
              <style>
                body { font-family: sans-serif; width: $widthCss; margin: 0 auto; padding: 12px; color: #1E1316; font-size: $fontSize; background: #FFFDFB; }
                .header { text-align: center; border-bottom: 2px solid #8D1525; padding-bottom: 8px; margin-bottom: 10px; }
                .brand { color: #8D1525; font-size: 1.35em; font-weight: bold; margin: 0; }
                .sub { color: #C6A16B; font-size: 0.9em; letter-spacing: 1px; margin: 2px 0; }
                .meta { font-size: 0.88em; margin-bottom: 10px; line-height: 1.5; }
                table { width: 100%; border-collapse: collapse; margin-bottom: 10px; }
                th { border-bottom: 1px solid #C6A16B; padding: 5px 2px; text-align: right; color: #8D1525; }
                td { border-bottom: 1px dashed #D9A0AA; padding: 5px 2px; }
                .totals { border-top: 2px solid #8D1525; padding-top: 8px; line-height: 1.7; }
                .row { display: flex; justify-content: space-between; }
                .grand { font-weight: bold; font-size: 1.15em; color: #8D1525; }
                .footer { text-align: center; margin-top: 14px; font-size: 0.85em; color: #6B5359; border-top: 1px solid #F8E8E9; padding-top: 8px; }
              </style>
            </head>
            <body>
              <div class="header">
                ${if (!logoDataUri.isNullOrBlank()) "<img src=\"$logoDataUri\" style=\"width:72px;height:72px;object-fit:contain;margin-bottom:4px;\" alt=\"ASHRI BOUTIQUE\" />" else ""}
                <p class="brand">${escapeHtml(settings.storeNameAr)}</p>
                <p class="sub">${escapeHtml(settings.storeNameEn)}</p>
                <div>${escapeHtml(settings.address)}</div>
                <div>${escapeHtml(settings.phone)}</div>
              </div>
              <div class="meta">
                <div><strong>رقم الفاتورة:</strong> ${escapeHtml(invoice.invoiceNumber)}</div>
                <div><strong>التاريخ:</strong> ${formatDateTime(invoice.createdAt)}</div>
                <div><strong>الكاشير:</strong> ${escapeHtml(invoice.cashierName)}</div>
                <div><strong>العميل:</strong> ${escapeHtml(invoice.customerName)}</div>
              </div>
              <table>
                <thead>
                  <tr><th>المنتج</th><th style="text-align:center;">الكمية</th><th style="text-align:left;">السعر</th><th style="text-align:left;">الإجمالي</th></tr>
                </thead>
                <tbody>$rows</tbody>
              </table>
              <div class="totals">
                <div class="row"><span>المجموع الفرعي:</span><span>${formatCurrency(invoice.subtotal, settings.currencyCode)}</span></div>
                <div class="row"><span>الخصم:</span><span>${formatCurrency(invoice.discount, settings.currencyCode)}</span></div>
                <div class="row grand"><span>الإجمالي النهائي:</span><span>${formatCurrency(invoice.totalAmount, settings.currencyCode)}</span></div>
                <div class="row"><span>المدفوع:</span><span>${formatCurrency(invoice.paidAmount, settings.currencyCode)}</span></div>
                <div class="row"><span>المتبقي:</span><span>${formatCurrency(invoice.remainingBalance, settings.currencyCode)}</span></div>
              </div>
              <div class="footer">${escapeHtml(settings.receiptFooter)}</div>
            </body>
            </html>
        """.trimIndent()
    }

    fun buildReturnReceiptHtml(
        record: ReturnRecordEntity,
        settings: StoreSettingsEntity
    ): String {
        return """
            <!DOCTYPE html>
            <html dir="rtl" lang="ar">
            <head><meta charset="UTF-8" /><style>body{font-family:sans-serif;padding:16px;color:#1E1316;}h2{color:#8D1525;}</style></head>
            <body>
              <h2>${escapeHtml(settings.storeNameAr)} | إشعار مرتجع</h2>
              <p><strong>رقم المرتجع:</strong> ${escapeHtml(record.returnNumber)}</p>
              <p><strong>الفاتورة الأصلية:</strong> ${escapeHtml(record.originalInvoiceNumber)}</p>
              <p><strong>العميل:</strong> ${escapeHtml(record.customerName)}</p>
              <p><strong>التاريخ:</strong> ${formatDateTime(record.createdAt)}</p>
              <p><strong>قيمة الاسترداد:</strong> ${formatCurrency(record.totalRefund, settings.currencyCode)}</p>
              <p><strong>طريقة الاسترداد:</strong> ${record.refundMethod.name}</p>
              <p><strong>السبب:</strong> ${escapeHtml(record.reason)}</p>
              <p><strong>إعادة للمخزون:</strong> ${if (record.restockAccepted) "نعم" else "لا (تالف)"}</p>
            </body>
            </html>
        """.trimIndent()
    }

    fun printHtmlDocument(context: Context, jobName: String, html: String) {
        val webView = WebView(context)
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                if (printManager != null && view != null) {
                    val adapter = view.createPrintDocumentAdapter(jobName)
                    printManager.print(jobName, adapter, PrintAttributes.Builder().build())
                }
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }

    fun escapeHtml(text: String): String =
        text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
