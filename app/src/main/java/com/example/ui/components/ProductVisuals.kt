package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.entity.CategoryEntity
import com.example.data.entity.ProductEntity

@Composable
fun ProductThumbnail(
    product: ProductEntity,
    category: CategoryEntity?,
    modifier: Modifier = Modifier
) {
    val fallbackRes = when (category?.iconKey) {
        "perfume" -> R.drawable.img_cat_perfume
        "cosmetics", "accessories" -> R.drawable.img_cat_cosmetics
        "skincare", "lotion", "soap", "daily", "haircare" -> R.drawable.img_cat_skincare
        else -> R.drawable.ashri_official_logo
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFF8E8E9))
    ) {
        if (product.imageUri.isNotBlank()) {
            AsyncImage(
                model = product.imageUri,
                contentDescription = product.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Image(
                painter = painterResource(id = fallbackRes),
                contentDescription = product.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
fun BarcodePreviewCard(
    productName: String,
    barcode: String,
    priceText: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White)
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "ASHRI BOUTIQUE | أشري بوتيك",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = Color(0xFF8D1525)
        )
        Text(
            text = productName,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = Color(0xFF1E1316)
        )
        Spacer(Modifier.height(8.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .height(48.dp)
        ) {
            val bars = barcode.ifBlank { "6221001000000" }.flatMap { ch ->
                val code = ch.code
                listOf((code % 3) + 1, ((code / 3) % 2) + 1, ((code / 7) % 3) + 1, 1)
            }
            val totalUnits = bars.sum().coerceAtLeast(1)
            val unitW = size.width / totalUnits
            var x = 0f
            bars.forEachIndexed { idx, w ->
                val barW = w * unitW
                if (idx % 2 == 0) {
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset(x, 0f),
                        size = Size(barW, size.height)
                    )
                }
                x += barW
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = barcode,
            style = MaterialTheme.typography.labelMedium,
            color = Color.Black
        )
        Text(
            text = priceText,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = Color(0xFF8D1525)
        )
    }
}
