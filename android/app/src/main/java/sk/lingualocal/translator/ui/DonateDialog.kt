package sk.lingualocal.translator.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

object ProjectLinks {
    const val WEBSITE_URL = "https://offlinetranslator.app"
    const val GITHUB_URL = "https://github.com/wilderko/perfect-offline-translator"
    const val EMAIL = "info@offlinetranslator.app"

    // Connected to user's self-hosted AlbyHub node on ubuntu.nethemba.com:8080
    const val LIGHTNING_ADDRESS = "liberationtravel@getalby.com"
    const val LIGHTNING_LNURL = "LNURL1DP68GURN8GHJ7EM9W3SKCCNE9E3K7MF09EMK2MRV944KUMMHDCHKCMN4WFK8QTMVD93X2UNPW35K7MN5WFSHVETV05X2E7"
    const val XMR_ADDRESS = "85jbhNcDuhhC9YXUFFbcEaN38Gv42T4xwCoMPqxbhZC1jJBtVPcsAxXb1BTk7ZzZKdefHGF18BEdGiy1Z11uTv7G77YKjK5"
    const val ZEC_ADDRESS = "u1q5xmxesfqkkfxlg7vg4hywk6zvzuqlfnmwcve45a4h6a087g83x5c6uesg2dl25gvzeexqnun6t0flvph37wpry8ywjqqm7339j029nuyyvz8tdcdhdvcy2jyzaw4uyvy75ul9l0lhg00x4s9dvhm29l0kwttd0ge0f5f2urrg63hjtf"
}

private fun generateOfflineQr(payload: String, sizePx: Int = 512): ImageBitmap? {
    return try {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val offset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[offset + x] = if (matrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE
            }
        }
        Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888).asImageBitmap()
    } catch (_: Throwable) {
        null
    }
}

fun openExternalUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Throwable) {
        Toast.makeText(context, url, Toast.LENGTH_LONG).show()
    }
}

private fun copyToClipboard(context: Context, label: String, text: String, toastMsg: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
}

@Composable
fun DonateDialog(
    s: UiStrings,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var selectedCoin by remember { mutableIntStateOf(0) } // 0 = BTC Lightning, 1 = XMR, 2 = ZEC

    val (coinTitle, displayValue, qrPayload, uriToOpen) = when (selectedCoin) {
        0 -> Quad(
            "⚡ Bitcoin Lightning (AlbyHub)",
            ProjectLinks.LIGHTNING_ADDRESS,
            "lightning:${ProjectLinks.LIGHTNING_LNURL}",
            "lightning:${ProjectLinks.LIGHTNING_LNURL}",
        )
        1 -> Quad(
            "Monero (XMR)",
            ProjectLinks.XMR_ADDRESS,
            "monero:${ProjectLinks.XMR_ADDRESS}",
            "monero:${ProjectLinks.XMR_ADDRESS}",
        )
        else -> Quad(
            "Zcash Shielded (ZEC)",
            ProjectLinks.ZEC_ADDRESS,
            "zcash:${ProjectLinks.ZEC_ADDRESS}",
            "zcash:${ProjectLinks.ZEC_ADDRESS}",
        )
    }

    val qrBitmap = remember(qrPayload) { generateOfflineQr(qrPayload) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Bolt, contentDescription = null, tint = Color(0xFFF59E0B))
                Text(s.donateTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    s.donateSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = selectedCoin == 0,
                        onClick = { selectedCoin = 0 },
                        label = { Text("⚡ BTC LN", fontSize = 12.sp) },
                    )
                    FilterChip(
                        selected = selectedCoin == 1,
                        onClick = { selectedCoin = 1 },
                        label = { Text("XMR", fontSize = 12.sp) },
                    )
                    FilterChip(
                        selected = selectedCoin == 2,
                        onClick = { selectedCoin = 2 },
                        label = { Text("ZEC", fontSize = 12.sp) },
                    )
                }

                Text(coinTitle, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)

                if (qrBitmap != null) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .background(Color.White, RoundedCornerShape(12.dp))
                                .padding(10.dp)
                        ) {
                            Image(
                                bitmap = qrBitmap,
                                contentDescription = coinTitle,
                                modifier = Modifier.size(180.dp),
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = displayValue,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.padding(10.dp),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            copyToClipboard(context, coinTitle, displayValue, "${s.addressCopiedToast} ✓")
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s.copyAddressBtn, fontSize = 12.sp)
                    }
                    if (selectedCoin == 0) {
                        OutlinedButton(
                            onClick = { openExternalUrl(context, uriToOpen) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFD97706)),
                        ) {
                            Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Wallet", fontSize = 12.sp)
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(onClick = { openExternalUrl(context, ProjectLinks.WEBSITE_URL) }) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(s.websiteLabel, fontSize = 12.sp)
                    }
                    TextButton(onClick = { openExternalUrl(context, ProjectLinks.GITHUB_URL) }) {
                        Text(s.sourceCodeLabel, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(s.closeBtn)
            }
        },
    )
}

private data class Quad(
    val first: String,
    val second: String,
    val third: String,
    val fourth: String,
)
