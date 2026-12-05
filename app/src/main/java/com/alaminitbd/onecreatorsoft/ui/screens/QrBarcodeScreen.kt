package com.alaminitbd.onecreatorsoft.ui.screens

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.services.ClipboardService
import com.alaminitbd.onecreatorsoft.services.ExternalIntentService
import com.alaminitbd.onecreatorsoft.ui.theme.BackgroundDark
import com.alaminitbd.onecreatorsoft.ui.toolbox.BarcodeEngine
import com.alaminitbd.onecreatorsoft.ui.toolbox.StudioBarcodeFormat
import java.io.File
import java.io.FileOutputStream

enum class QrDataType(val label: String, val defaultTemplate: String) {
    LINK("Link", "https://"),
    TEXT("Text", ""),
    WIFI("Wi-Fi", "WIFI:S:MyNetwork;T:WPA;P:MyPassword;;"),
    PHONE("Phone", "tel:+"),
    WHATSAPP("WhatsApp", "https://wa.me/"),
    VCARD("vCard", "BEGIN:VCARD\nVERSION:3.0\nFN:AR Creator\nTEL:+8801700000000\nEMAIL:creator@alaminitbd.com\nEND:VCARD")
}

fun resolveQrInputOnTypeChange(
    currentInput: String,
    previousType: QrDataType,
    newType: QrDataType
): String {
    return if (currentInput.isBlank() || currentInput == previousType.defaultTemplate) {
        newType.defaultTemplate
    } else {
        currentInput
    }
}

data class QrColorChoice(val name: String, val colorInt: Int, val composeColor: Color)

private enum class GeneratorTab { QR_CODE, BARCODE_1D }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QrBarcodeScreen(
    currentLang: AppLanguage,
    context: Context,
    onBack: () -> Unit,
    onOpenScanner: () -> Unit = {}
) {
    var activeTab by remember { mutableStateOf(GeneratorTab.QR_CODE) }

    // QR Code state (preserved cleanly)
    var inputText by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(QrDataType.LINK) }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val colorChoices = remember {
        listOf(
            QrColorChoice("Black", android.graphics.Color.BLACK, Color.Black),
            QrColorChoice("Cyan", android.graphics.Color.rgb(0, 229, 255), Color(0xFF00E5FF)),
            QrColorChoice("Purple", android.graphics.Color.rgb(168, 85, 247), Color(0xFFA855F7)),
            QrColorChoice("Green", android.graphics.Color.rgb(0, 230, 118), Color(0xFF00E676))
        )
    }
    var selectedColor by remember { mutableStateOf(colorChoices[0]) }

    // 1D Barcode state
    val oneDFormats = remember {
        listOf(
            StudioBarcodeFormat.CODE_128,
            StudioBarcodeFormat.CODE_39,
            StudioBarcodeFormat.EAN_13,
            StudioBarcodeFormat.UPC_A
        )
    }
    var selectedBarcodeFormat by remember { mutableStateOf(StudioBarcodeFormat.CODE_128) }
    var barcodeInput by remember { mutableStateOf("") }
    var selectedBarcodeColor by remember { mutableStateOf(BarcodeEngine.safeBarcodeColors.first()) }
    var quietZonePx by remember { mutableStateOf(28) }
    var showBarcodeHumanText by remember { mutableStateOf(true) }
    var barcodeBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val barcodeValidation = remember(selectedBarcodeFormat, barcodeInput) {
        BarcodeEngine.validateInput(selectedBarcodeFormat, barcodeInput)
    }

    LaunchedEffect(inputText, selectedColor) {
        if (inputText.isBlank()) {
            qrBitmap = null
        } else {
            qrBitmap = BarcodeEngine.generateBitmap(
                format = StudioBarcodeFormat.QR_CODE,
                content = inputText,
                foregroundColor = selectedColor.colorInt,
                quietZonePx = 16,
                includeHumanReadableText = false
            ).getOrNull()
        }
    }

    LaunchedEffect(
        selectedBarcodeFormat,
        barcodeInput,
        selectedBarcodeColor,
        quietZonePx,
        showBarcodeHumanText
    ) {
        if (!barcodeValidation.isValid) {
            barcodeBitmap = null
        } else {
            barcodeBitmap = BarcodeEngine.generateBitmap(
                format = selectedBarcodeFormat,
                content = barcodeInput,
                foregroundColor = selectedBarcodeColor.colorInt,
                quietZonePx = quietZonePx,
                includeHumanReadableText = showBarcodeHumanText
            ).getOrNull()
        }
    }

    fun saveBitmapAsPng(bmp: Bitmap, prefix: String) {
        try {
            val filename = "${prefix}_${System.currentTimeMillis()}.png"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/AR Creator Studio")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, stream)
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    context.contentResolver.update(uri, values, null, null)
                    Toast.makeText(context, Strings.get(currentLang, "barcode_saved_pictures"), Toast.LENGTH_LONG).show()
                    return
                }
            }
            val exportsDir = File(context.filesDir, "toolbox_exports/barcodes").apply { mkdirs() }
            val file = File(exportsDir, filename)
            FileOutputStream(file).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            Toast.makeText(context, "${Strings.get(currentLang, "saved")}: ${file.name}", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "PNG save failed: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareBitmapAndText(bmp: Bitmap, text: String, prefix: String) {
        try {
            val shareDir = File(context.cacheDir, "shared_toolbox").apply { mkdirs() }
            val cachePath = File(shareDir, "${prefix}_share.png")
            FileOutputStream(cachePath).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val contentUri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", cachePath)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_TEXT, text)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val imageResult = ExternalIntentService.shareChooser(
                context = context,
                intent = shareIntent,
                chooserTitle = Strings.get(currentLang, "share_code"),
                fallbackMessage = ""
            )
            if (imageResult.isSuccess) return
        } catch (_: Exception) {
            // Fall through to text share
        }

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        ExternalIntentService.shareChooser(
            context = context,
            intent = sendIntent,
            chooserTitle = Strings.get(currentLang, "share_code"),
            fallbackMessage = Strings.get(currentLang, "no_app_for_link")
        )
    }

    val scrollState = rememberScrollState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("qr_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = Strings.get(currentLang, "back"),
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = Strings.get(currentLang, "qr_barcode_title"),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                OutlinedButton(
                    onClick = onOpenScanner,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFF00E5FF)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("open_scanner_shortcut")
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCodeScanner,
                        contentDescription = Strings.get(currentLang, "scanner_title"),
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = Strings.get(currentLang, "scan_now"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00E5FF)
                    )
                }
            }

            // Mode Switcher: QR Code | 1D Barcode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF131D31))
                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val qrSelected = activeTab == GeneratorTab.QR_CODE
                val barSelected = activeTab == GeneratorTab.BARCODE_1D

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (qrSelected) Color(0xFF00E5FF) else Color.Transparent)
                        .clickable { activeTab = GeneratorTab.QR_CODE }
                        .padding(vertical = 10.dp)
                        .testTag("tab_qr_generator"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.QrCode,
                            contentDescription = null,
                            tint = if (qrSelected) Color(0xFF0F172A) else Color(0xFF94A3B8),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = Strings.get(currentLang, "qr_mode_tab"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (qrSelected) Color(0xFF0F172A) else Color(0xFF94A3B8)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (barSelected) Color(0xFF00E5FF) else Color.Transparent)
                        .clickable { activeTab = GeneratorTab.BARCODE_1D }
                        .padding(vertical = 10.dp)
                        .testTag("tab_barcode_generator"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.ViewWeek,
                            contentDescription = null,
                            tint = if (barSelected) Color(0xFF0F172A) else Color(0xFF94A3B8),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = Strings.get(currentLang, "barcode_1d_mode_tab"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (barSelected) Color(0xFF0F172A) else Color(0xFF94A3B8)
                        )
                    }
                }
            }

            if (activeTab == GeneratorTab.QR_CODE) {
                // QR Content Type Selector Chips
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = Strings.get(currentLang, "qr_content_type"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF38BDF8)
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        QrDataType.values().forEach { type ->
                            val isSel = selectedType == type
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSel) Color(0xFF38BDF8) else Color(0xFF131D31))
                                    .border(1.dp, if (isSel) Color(0xFF38BDF8) else Color(0xFF1E293B), RoundedCornerShape(12.dp))
                                    .clickable {
                                        val previousType = selectedType
                                        selectedType = type
                                        inputText = resolveQrInputOnTypeChange(
                                            currentInput = inputText,
                                            previousType = previousType,
                                            newType = type
                                        )
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = type.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) Color(0xFF0F172A) else Color(0xFF94A3B8)
                                )
                            }
                        }
                    }
                }

                // Input TextField Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF131D31))
                        .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(18.dp))
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = selectedType.label,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF94A3B8)
                        )

                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            placeholder = {
                                Text(
                                    text = when (selectedType) {
                                        QrDataType.LINK -> "https://mychannel.com"
                                        QrDataType.TEXT -> "Enter any text or note"
                                        QrDataType.WIFI -> "WIFI:S:Network;T:WPA;P:Password;;"
                                        QrDataType.PHONE -> "+1 234 567 8900"
                                        QrDataType.WHATSAPP -> "https://wa.me/1234567890"
                                        QrDataType.VCARD -> "vCard info"
                                    },
                                    color = Color(0xFF64748B)
                                )
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00E5FF),
                                unfocusedBorderColor = Color(0xFF334155),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("qr_input_field"),
                            maxLines = 4
                        )
                    }
                }

                // Color Selector Row
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = Strings.get(currentLang, "qr_color_label"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF38BDF8)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        colorChoices.forEach { choice ->
                            val isSel = selectedColor == choice
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSel) Color(0xFF1E293B) else Color(0xFF131D31))
                                    .border(
                                        width = if (isSel) 2.dp else 1.dp,
                                        color = if (isSel) choice.composeColor else Color(0xFF1E293B),
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable { selectedColor = choice }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(choice.composeColor)
                                            .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = choice.name,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSel) Color.White else Color(0xFF94A3B8)
                                    )
                                }
                            }
                        }
                    }

                    val contrast = BarcodeEngine.calculateContrastRatio(selectedColor.colorInt)
                    if (contrast < 4.5) {
                        Text(
                            text = Strings.get(currentLang, "low_contrast_scan_warning"),
                            fontSize = 11.sp,
                            color = Color(0xFFFACC15)
                        )
                    }
                }

                // QR Preview Card or Empty State
                val currentBmp = qrBitmap
                if (currentBmp != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xFF131D31))
                            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(22.dp))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White,
                                modifier = Modifier
                                    .size(230.dp)
                                    .padding(8.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Image(
                                        bitmap = currentBmp.asImageBitmap(),
                                        contentDescription = "Generated QR Code",
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = inputText.take(45) + if (inputText.length > 45) "..." else "",
                                fontSize = 12.sp,
                                color = Color(0xFF94A3B8),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { saveBitmapAsPng(currentBmp, "QRCode") },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("save_qr_png_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, tint = Color(0xFF0F172A))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = Strings.get(currentLang, "save_as_png"),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A)
                            )
                        }

                        Button(
                            onClick = { shareBitmapAndText(currentBmp, inputText, "qr") },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA855F7)),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("share_qr_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = Strings.get(currentLang, "share_code"),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            ClipboardService.copyText(context, inputText)
                            Toast.makeText(context, Strings.get(currentLang, "copied"), Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF38BDF8)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = Strings.get(currentLang, "copy_content"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xFF131D31))
                            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(22.dp))
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x2200E676)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.QrCode,
                                    contentDescription = null,
                                    tint = Color(0xFF00E676),
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = Strings.get(currentLang, "qr_mode_tab"),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = Strings.get(currentLang, "qr_empty_hint"),
                                fontSize = 13.sp,
                                color = Color(0xFF94A3B8),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                // 1D BARCODE GENERATOR MODE
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = Strings.get(currentLang, "barcode_format_label"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF38BDF8)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        oneDFormats.forEach { format ->
                            val isSel = selectedBarcodeFormat == format
                            FilterChip(
                                selected = isSel,
                                onClick = { selectedBarcodeFormat = format },
                                label = {
                                    Text(
                                        text = format.displayName,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF00E5FF),
                                    selectedLabelColor = Color(0xFF0F172A),
                                    containerColor = Color(0xFF131D31),
                                    labelColor = Color(0xFF94A3B8)
                                ),
                                modifier = Modifier.testTag("barcode_format_${format.name.lowercase()}")
                            )
                        }
                    }
                }

                // Barcode Value Input & Validation
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF131D31))
                        .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(18.dp))
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = selectedBarcodeFormat.hintText,
                            fontSize = 12.sp,
                            color = Color(0xFF94A3B8)
                        )

                        OutlinedTextField(
                            value = barcodeInput,
                            onValueChange = { barcodeInput = it },
                            singleLine = true,
                            isError = barcodeInput.isNotBlank() && !barcodeValidation.isValid,
                            keyboardOptions = when (selectedBarcodeFormat) {
                                StudioBarcodeFormat.EAN_13, StudioBarcodeFormat.UPC_A ->
                                    KeyboardOptions(keyboardType = KeyboardType.Number)
                                StudioBarcodeFormat.CODE_39 ->
                                    KeyboardOptions(capitalization = KeyboardCapitalization.Characters)
                                else -> KeyboardOptions.Default
                            },
                            placeholder = {
                                Text(
                                    text = when (selectedBarcodeFormat) {
                                        StudioBarcodeFormat.CODE_128 -> "CREATOR-2026-01"
                                        StudioBarcodeFormat.CODE_39 -> "ITEM-1042"
                                        StudioBarcodeFormat.EAN_13 -> "4006381333931"
                                        StudioBarcodeFormat.UPC_A -> "036000291452"
                                        else -> ""
                                    },
                                    color = Color(0xFF64748B)
                                )
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00E5FF),
                                unfocusedBorderColor = Color(0xFF334155),
                                errorBorderColor = Color(0xFFF87171),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                errorTextColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("barcode_input_field")
                        )

                        if (barcodeInput.isNotBlank() && !barcodeValidation.isValid) {
                            Surface(
                                color = Color(0xFF3B0D12),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = barcodeValidation.message ?: "",
                                        fontSize = 12.sp,
                                        color = Color(0xFFFCA5A5)
                                    )
                                    val completeSuggestion = barcodeValidation.suggestedCompleteCode
                                    val checkDigit = barcodeValidation.suggestedCheckDigit
                                    if (completeSuggestion != null && checkDigit != null) {
                                        Button(
                                            onClick = { barcodeInput = completeSuggestion },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("apply_checksum_button")
                                        ) {
                                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = Color(0xFF0F172A), modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "${Strings.get(currentLang, "apply_checksum")}: $completeSuggestion",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF0F172A)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Scan-Reliable Color, Quiet Zone & Caption Options
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF131D31))
                        .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = Strings.get(currentLang, "barcode_color_safe"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF38BDF8)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BarcodeEngine.safeBarcodeColors.forEach { option ->
                            val isSel = selectedBarcodeColor == option
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSel) Color(0xFF1E293B) else Color(0xFF0F172A))
                                    .border(
                                        width = if (isSel) 2.dp else 1.dp,
                                        color = if (isSel) Color(0xFF00E5FF) else Color(0xFF334155),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { selectedBarcodeColor = option }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(Color(option.colorInt))
                                            .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = option.label,
                                        fontSize = 10.sp,
                                        color = if (isSel) Color.White else Color(0xFF94A3B8),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${Strings.get(currentLang, "quiet_zone_label")}: ${quietZonePx}px",
                            fontSize = 12.sp,
                            color = Color(0xFFCBD5E1)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(16 to "S", 28 to "M", 44 to "L").forEach { (px, tag) ->
                                FilterChip(
                                    selected = quietZonePx == px,
                                    onClick = { quietZonePx = px },
                                    label = { Text(tag, fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = Strings.get(currentLang, "show_human_readable_digits"),
                            fontSize = 12.sp,
                            color = Color(0xFFCBD5E1)
                        )
                        Switch(
                            checked = showBarcodeHumanText,
                            onCheckedChange = { showBarcodeHumanText = it }
                        )
                    }
                }

                // Rendered 1D Barcode Card
                val currentBarcodeBmp = barcodeBitmap
                if (currentBarcodeBmp != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xFF131D31))
                            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(22.dp))
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Image(
                                    bitmap = currentBarcodeBmp.asImageBitmap(),
                                    contentDescription = "${selectedBarcodeFormat.displayName} Barcode",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 120.dp, max = 180.dp)
                                        .padding(10.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "${selectedBarcodeFormat.displayName} • ${barcodeInput.trim()}",
                                fontSize = 12.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { saveBitmapAsPng(currentBarcodeBmp, selectedBarcodeFormat.name) },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("save_barcode_png_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, tint = Color(0xFF0F172A))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = Strings.get(currentLang, "save_as_png"),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A)
                            )
                        }

                        Button(
                            onClick = { shareBitmapAndText(currentBarcodeBmp, barcodeInput.trim(), "barcode") },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA855F7)),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("share_barcode_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = Strings.get(currentLang, "share_code"),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            ClipboardService.copyText(context, barcodeInput.trim())
                            Toast.makeText(context, Strings.get(currentLang, "copied"), Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF38BDF8)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = Strings.get(currentLang, "copy_content"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xFF131D31))
                            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(22.dp))
                            .padding(28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.ViewWeek,
                                contentDescription = null,
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = Strings.get(currentLang, "barcode_1d_mode_tab"),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = Strings.get(currentLang, "barcode_empty_hint"),
                                fontSize = 12.sp,
                                color = Color(0xFF94A3B8),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
