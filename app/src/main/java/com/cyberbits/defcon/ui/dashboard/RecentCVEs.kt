package com.cyberbits.defcon.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberbits.defcon.data.entity.ArticleEntity
import com.cyberbits.defcon.pipeline.Deduplicator
import com.cyberbits.defcon.ui.common.WidgetCard
import com.cyberbits.defcon.ui.common.openUrl
import com.cyberbits.defcon.ui.theme.DefconColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecentCVEs(articles: List<ArticleEntity>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // Pure f(articles): recompute only when the article list changes, not on every recomposition.
    val cves = remember(articles) {
        val found = LinkedHashSet<String>()
        for (a in articles.take(50)) {
            for (m in Deduplicator.CVE_REGEX.findAll("${a.title} ${a.summary}")) {
                found += m.value.uppercase()
                if (found.size >= MAX_CVES) break
            }
            if (found.size >= MAX_CVES) break
        }
        found.toList()
    }

    WidgetCard("Recent CVEs", modifier, emptyText = "No CVEs detected in current articles".takeIf { cves.isEmpty() }) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            cves.forEach { id ->
                Text(
                    id,
                    color = DefconColors.level5,
                    style = TextStyle(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(DefconColors.level5.copy(alpha = 0.12f))
                        .border(0.5.dp, DefconColors.level5.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                        .clickable { openUrl(context, "https://nvd.nist.gov/vuln/detail/$id") }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

private const val MAX_CVES = 8
