package com.cyberbits.defcon.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberbits.defcon.data.entity.ArticleEntity
import com.cyberbits.defcon.pipeline.Scorer
import com.cyberbits.defcon.ui.common.WidgetCard
import com.cyberbits.defcon.ui.common.openUrl
import com.cyberbits.defcon.ui.theme.levelColorOnSurface

@Composable
fun TopThreatsWidget(articles: List<ArticleEntity>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // Pure f(articles): recompute only when the article list changes, not on every recomposition.
    val top = remember(articles) {
        articles.take(20).sortedByDescending { it.defconScore }.take(5)
    }

    WidgetCard("Top threats", modifier, emptyText = "No articles yet".takeIf { top.isEmpty() }) {
        top.forEach { article ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clickable { openUrl(context, article.url) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val level = Scorer.levelFromScore(article.defconScore)
                Box(
                    modifier = Modifier
                        .size(width = 3.dp, height = 22.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(levelColorOnSurface(level)),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    article.title,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    style = TextStyle(fontSize = 12.sp),
                )
            }
        }
    }
}
