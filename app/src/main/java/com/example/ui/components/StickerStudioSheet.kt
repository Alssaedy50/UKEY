package com.example.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stickers.PhotoStickerShape
import com.example.stickers.StickerAnimation
import com.example.stickers.StickerItem
import com.example.stickers.StickerRepository
import com.example.stickers.TextStickerStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StickerStudioBottomSheet(
    stickers: List<StickerItem>,
    pickedPhotoUri: Uri?,
    onPickPhoto: () -> Unit,
    onClearPickedPhoto: () -> Unit,
    onStickersChanged: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("نص", "صورة", "ملصقاتي (${stickers.size})")
    var isBusy by remember { mutableStateOf(false) }

    // Text sticker state
    var stickerText by remember { mutableStateOf("ألف مبروك ✨") }
    var textStyle by remember { mutableStateOf(TextStickerStyle.GLOW_PILL) }
    var textAnim by remember { mutableStateOf(StickerAnimation.PULSE) }
    val palette = remember {
        listOf(
            Color(0xFF00E5FF),
            Color(0xFFFFD54F),
            Color(0xFF69F0AE),
            Color(0xFFFF4081),
            Color(0xFFB388FF),
            Color(0xFFFFFFFF),
            Color(0xFFFF6E40)
        )
    }
    var selectedColor by remember { mutableStateOf(palette.first()) }

    // Photo sticker state
    var photoShape by remember { mutableStateOf(PhotoStickerShape.CIRCLE) }
    var photoWhiteBorder by remember { mutableStateOf(true) }
    var photoCaption by remember { mutableStateOf("") }
    var photoAnim by remember { mutableStateOf(StickerAnimation.NONE) }
    var decodedPhoto by remember { mutableStateOf<Bitmap?>(null) }

    // Switch to photo tab automatically when user picks a photo
    LaunchedEffect(pickedPhotoUri) {
        if (pickedPhotoUri != null) {
            activeTab = 1
            decodedPhoto = withContext(Dispatchers.IO) {
                StickerRepository.decodeSampledPhoto(ctx, pickedPhotoUri, 320)
            }
        } else {
            decodedPhoto = null
        }
    }

    // Live animation preview ticker
    var animPhase by remember { mutableStateOf(0f) }
    LaunchedEffect(activeTab, textAnim, photoAnim) {
        val activeAnim = if (activeTab == 0) textAnim else photoAnim
        if (activeAnim == StickerAnimation.NONE) {
            animPhase = 0f
        } else {
            while (true) {
                animPhase = (animPhase + 0.083f) % 1f
                delay(80L)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ModalSheetHeader(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "الملصقات",
                    subtitle = "ثابتة ومتحركة لواتساب وتيليجرام أوفلاين",
                    onClose = onDismiss
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    tabs.forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = activeTab == idx,
                            onClick = { activeTab = idx },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                            icon = {}
                        ) {
                            Text(label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                when (activeTab) {
                    0 -> {
                        // Live text sticker preview
                        val previewBmp = remember(stickerText, textStyle, selectedColor, textAnim, animPhase) {
                            StickerRepository.renderTextStickerFrame(
                                text = stickerText,
                                style = textStyle,
                                colorArgb = selectedColor.toArgb(),
                                animation = textAnim,
                                phase = animPhase,
                                size = 256
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(168.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = previewBmp.asImageBitmap(),
                                contentDescription = "معاينة الملصق",
                                modifier = Modifier.size(152.dp)
                            )
                        }

                        OutlinedTextField(
                            value = stickerText,
                            onValueChange = { if (it.length <= 40) stickerText = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("اكتب نص الملصق...") },
                            singleLine = false,
                            maxLines = 2,
                            shape = RoundedCornerShape(14.dp)
                        )

                        Text("النمط", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextStickerStyle.entries.forEach { st ->
                                FilterChip(
                                    selected = textStyle == st,
                                    onClick = { textStyle = st },
                                    label = { Text(st.labelAr) }
                                )
                            }
                        }

                        Text("اللون", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            palette.forEach { c ->
                                val isSel = c == selectedColor
                                Box(
                                    modifier = Modifier
                                        .size(if (isSel) 34.dp else 28.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                        .border(
                                            width = if (isSel) 2.5.dp else 1.dp,
                                            color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        )
                                        .clickable { selectedColor = c }
                                )
                            }
                        }

                        Text("الحركة", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StickerAnimation.entries.forEach { anim ->
                                FilterChip(
                                    selected = textAnim == anim,
                                    onClick = { textAnim = anim },
                                    label = { Text(anim.labelAr) }
                                )
                            }
                        }

                        Button(
                            onClick = {
                                if (isBusy || stickerText.isBlank()) return@Button
                                isBusy = true
                                scope.launch {
                                    val saved = withContext(Dispatchers.IO) {
                                        StickerRepository.createTextSticker(
                                            context = ctx,
                                            text = stickerText,
                                            style = textStyle,
                                            colorArgb = selectedColor.toArgb(),
                                            animation = textAnim
                                        )
                                    }
                                    isBusy = false
                                    if (saved != null) {
                                        onStickersChanged()
                                        Toast.makeText(ctx, "تم حفظ الملصق وإضافته للكيبورد ✓", Toast.LENGTH_SHORT).show()
                                        activeTab = 2
                                    } else {
                                        Toast.makeText(ctx, "تعذر إنشاء الملصق", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = !isBusy && stickerText.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Text(if (textAnim == StickerAnimation.NONE) "حفظ ملصق ثابت" else "حفظ ملصق متحرك")
                            }
                        }
                    }

                    1 -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(176.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                                .clickable { onPickPhoto() },
                            contentAlignment = Alignment.Center
                        ) {
                            val src = decodedPhoto
                            if (src != null) {
                                val photoPreview = remember(src, photoShape, photoWhiteBorder, photoCaption, photoAnim, animPhase) {
                                    StickerRepository.renderPhotoStickerFrame(
                                        source = src,
                                        shape = photoShape,
                                        whiteBorder = photoWhiteBorder,
                                        caption = photoCaption,
                                        animation = photoAnim,
                                        phase = animPhase,
                                        size = 256
                                    )
                                }
                                Image(
                                    bitmap = photoPreview.asImageBitmap(),
                                    contentDescription = "معاينة ملصق الصورة",
                                    modifier = Modifier.size(156.dp)
                                )
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Image,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text("انقر لاختيار صورة من المعرض", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onPickPhoto,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(if (pickedPhotoUri == null) "اختيار صورة" else "تغيير الصورة")
                        }

                        Text("القص", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            PhotoStickerShape.entries.forEach { sh ->
                                FilterChip(
                                    selected = photoShape == sh,
                                    onClick = { photoShape = sh },
                                    label = { Text(sh.labelAr) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("إطار أبيض", style = MaterialTheme.typography.titleSmall)
                            Switch(checked = photoWhiteBorder, onCheckedChange = { photoWhiteBorder = it })
                        }

                        OutlinedTextField(
                            value = photoCaption,
                            onValueChange = { if (it.length <= 20) photoCaption = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("نص فوق الصورة (اختياري)...") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )

                        Text("الحركة", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StickerAnimation.entries.forEach { anim ->
                                FilterChip(
                                    selected = photoAnim == anim,
                                    onClick = { photoAnim = anim },
                                    label = { Text(anim.labelAr) }
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val uri = pickedPhotoUri ?: return@Button
                                if (isBusy) return@Button
                                isBusy = true
                                scope.launch {
                                    val saved = withContext(Dispatchers.IO) {
                                        StickerRepository.createPhotoSticker(
                                            context = ctx,
                                            uri = uri,
                                            shape = photoShape,
                                            whiteBorder = photoWhiteBorder,
                                            caption = photoCaption,
                                            animation = photoAnim
                                        )
                                    }
                                    isBusy = false
                                    if (saved != null) {
                                        onClearPickedPhoto()
                                        photoCaption = ""
                                        onStickersChanged()
                                        Toast.makeText(ctx, "تم حفظ ملصق الصورة في الكيبورد ✓", Toast.LENGTH_SHORT).show()
                                        activeTab = 2
                                    } else {
                                        Toast.makeText(ctx, "تعذر تحويل الصورة إلى ملصق", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = !isBusy && pickedPhotoUri != null,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Text(if (photoAnim == StickerAnimation.NONE) "حفظ كملصق ثابت" else "حفظ كملصق متحرك")
                            }
                        }
                    }

                    else -> {
                        if (stickers.isEmpty()) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            ) {
                                Text(
                                    text = "لا توجد ملصقات محفوظة بعد. اصنع أول ملصق نصي أو مصور وسيظهر فوراً داخل تبويب الملصقات في كيبورد نُون.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        } else {
                            stickers.chunked(3).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowItems.forEach { item ->
                                        StickerGalleryCard(
                                            item = item,
                                            onShare = {
                                                runCatching {
                                                    val uri = StickerRepository.stickerUri(ctx, item)
                                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "image/webp"
                                                        putExtra(Intent.EXTRA_STREAM, uri)
                                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    }
                                                    ctx.startActivity(Intent.createChooser(intent, "إرسال الملصق"))
                                                }.onFailure {
                                                    Toast.makeText(ctx, "تعذر مشاركة الملصق", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            onDelete = {
                                                scope.launch(Dispatchers.IO) {
                                                    StickerRepository.deleteSticker(ctx, item.id)
                                                    withContext(Dispatchers.Main) { onStickersChanged() }
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StickerGalleryCard(
    item: StickerItem,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val thumb = remember(item.id, item.fileName) {
        runCatching {
            val f = StickerRepository.stickerFile(ctx, item)
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
        }.getOrNull()
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onShare),
                contentAlignment = Alignment.Center
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb.asImageBitmap(),
                        contentDescription = item.label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (item.animated) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(3.dp)
                    ) {
                        Text(
                            text = "متحرك",
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontSize = 9.sp,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(onClick = onShare, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Share, contentDescription = "مشاركة", modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "حذف",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
