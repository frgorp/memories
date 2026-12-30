package com.frgorp.memories.ui.camera

import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.frgorp.memories.model.IsbnUtils
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.atomic.AtomicBoolean

/**
 * CameraX [ImageAnalysis.Analyzer] powered by on-device ML Kit Barcode Scanning.
 *
 * Scans book back-cover barcodes (`EAN_13`, `EAN_8`, `QR_CODE`), validates payloads strictly via
 * [IsbnUtils.extractIsbnFromBarcode], locks on the first valid book ISBN to prevent duplicate
 * callbacks, and guarantees [ImageProxy.close] on every frame.
 */
class IsbnBarcodeAnalyzer(
    private val onIsbnDetected: (String) -> Unit,
    private val barcodeScanner: BarcodeScanner = createDefaultScanner(),
) : ImageAnalysis.Analyzer {

    private val locked = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        if (locked.get() || closed.get()) {
            imageProxy.close()
            return
        }
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        barcodeScanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                if (locked.get() || closed.get()) return@addOnSuccessListener
                for (barcode in barcodes) {
                    val rawValue = barcode.rawValue ?: continue
                    val extracted = IsbnUtils.extractIsbnFromBarcode(rawValue) ?: continue
                    if (locked.compareAndSet(false, true)) {
                        onIsbnDetected(extracted)
                        break
                    }
                }
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    /**
     * Releases the lock so scanning can resume if the user retries.
     */
    fun unlock() {
        locked.set(false)
    }

    /**
     * Releases the underlying ML Kit [BarcodeScanner]. Safe to invoke multiple times.
     */
    fun close() {
        if (closed.compareAndSet(false, true)) {
            runCatching { barcodeScanner.close() }
        }
    }

    companion object {
        fun createDefaultScanner(): BarcodeScanner {
            val options = BarcodeScannerOptions.Builder()
                .setBarcodeFormats(
                    Barcode.FORMAT_EAN_13,
                    Barcode.FORMAT_EAN_8,
                    Barcode.FORMAT_QR_CODE,
                )
                .build()
            return BarcodeScanning.getClient(options)
        }
    }
}
