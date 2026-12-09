package android.print

import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import java.io.File

/**
 * Drives a WebView's print adapter straight into a file. Lives in `android.print` because the
 * layout and write callbacks only have package-visible constructors.
 */
object PdfPrinter {
    fun print(adapter: PrintDocumentAdapter, out: File, done: (Throwable?) -> Unit) {
        val attrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setResolution(PrintAttributes.Resolution("pdf", "pdf", 600, 600))
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        adapter.onLayout(null, attrs, CancellationSignal(), object : PrintDocumentAdapter.LayoutResultCallback() {
            override fun onLayoutFinished(info: PrintDocumentInfo?, changed: Boolean) {
                val fd = ParcelFileDescriptor.open(out, ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE or ParcelFileDescriptor.MODE_READ_WRITE)
                adapter.onWrite(arrayOf(PageRange.ALL_PAGES), fd, CancellationSignal(), object : PrintDocumentAdapter.WriteResultCallback() {
                    override fun onWriteFinished(pages: Array<out PageRange>?) { fd.close(); adapter.onFinish(); done(null) }
                    override fun onWriteFailed(error: CharSequence?) { fd.close(); done(Exception(error?.toString() ?: "Write failed")) }
                    override fun onWriteCancelled() { fd.close(); done(Exception("Cancelled")) }
                })
            }
            override fun onLayoutFailed(error: CharSequence?) { done(Exception(error?.toString() ?: "Layout failed")) }
            override fun onLayoutCancelled() { done(Exception("Cancelled")) }
        }, Bundle())
    }
}
