package com.example.gymtracker

import android.content.Context
import android.util.Log
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

// ---------- Barcode-Scanner für Lebensmittel (nur Android) ----------
// Google Code Scanner (play-services-code-scanner) = einzige Bibliothek über das Template hinaus (vom Nutzer erlaubt).
// Kamera-Oberfläche und Erkennung laufen in den Google Play-Diensten → die App braucht KEINE Kamera-Berechtigung und
// bekommt nur die erkannte Zahl. Modul wird per Manifest-Eintrag (barcode_ui) schon bei der Installation geladen.
// Ergebnis → OpenFoodFacts.byBarcode (IngredientPage in NutritionScreens.kt). Web: kein Scanner, nur EAN eintippen.

object BarcodeScan {
    /**
     * Scanner öffnen. onResult = erkannte EAN/UPC (nur Ziffern); Abbrechen durch den Nutzer ruft nichts auf;
     * onError mit Text, z. B. ohne Play-Dienste oder wenn das Scanner-Modul noch geladen wird.
     */
    fun start(context: Context, onResult: (String) -> Unit, onError: (String) -> Unit) {
        val options = GmsBarcodeScannerOptions.Builder()
            // Lebensmittel tragen EAN-13/EAN-8 (Europa) bzw. UPC-A/UPC-E (USA)
            .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
            .enableAutoZoom()
            .build()
        try {
            GmsBarcodeScanning.getClient(context, options).startScan()
                .addOnSuccessListener { b ->
                    val code = b.rawValue?.filter { it.isDigit() }.orEmpty()
                    if (code.length >= 8) onResult(code)
                    else onError(tr("Kein Lebensmittel-Barcode erkannt.", "No food barcode recognized."))
                }
                .addOnFailureListener { e ->
                    Log.w("BarcodeScan", "Scan fehlgeschlagen", e)
                    onError(tr(
                        "Scanner nicht verfügbar (Google Play-Dienste nötig, beim ersten Mal wird er evtl. noch geladen). Tipp die Zahl unter dem Strichcode ein.",
                        "Scanner not available (needs Google Play services, it may still be downloading the first time). Type the number below the barcode instead."
                    ))
                }
        } catch (e: Exception) {
            Log.w("BarcodeScan", "Scanner nicht startbar", e)
            onError(tr(
                "Scanner nicht verfügbar (Google Play-Dienste nötig, beim ersten Mal wird er evtl. noch geladen). Tipp die Zahl unter dem Strichcode ein.",
                "Scanner not available (needs Google Play services, it may still be downloading the first time). Type the number below the barcode instead."
            ))
        }
    }
}
