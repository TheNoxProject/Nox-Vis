package com.noxproject.noxdiet.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noxproject.noxdiet.R
import com.noxproject.noxdiet.ui.theme.NoxColors

/**
 * The developer credit, shown at the bottom of every settings and menu/info screen:
 * "Developed by" in muted grey (#7D858F) followed by "Priyam Rai" in white (#FFFFFF),
 * on a single line in small, elegant type.
 *
 * Use this one composable everywhere so the credit can never drift or be forgotten.
 */
@Composable
fun DeveloperCreditFooter(modifier: Modifier = Modifier) {
    val label = stringResource(R.string.credit_developed_by)
    val name = stringResource(R.string.credit_name)
    val description = stringResource(R.string.credit_content_description)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp, horizontal = 16.dp)
            .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = NoxColors.CreditLabel, fontWeight = FontWeight.Normal)) {
                    append("$label ")
                }
                withStyle(SpanStyle(color = NoxColors.CreditName, fontWeight = FontWeight.Medium)) {
                    append(name)
                }
            },
            fontSize = 12.sp,
            letterSpacing = 0.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
