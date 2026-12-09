package org.hermestalk.aac.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R

private data class CreditCardSpec(
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int
)

private val CREDIT_ITEMS = listOf(
    CreditCardSpec(R.string.credits_hermestalk_title, R.string.credits_hermestalk_body),
    CreditCardSpec(R.string.credits_arasaac_title, R.string.credits_arasaac_body),
    CreditCardSpec(R.string.credits_mulberry_title, R.string.credits_mulberry_body),
    CreditCardSpec(R.string.credits_picom_title, R.string.credits_picom_body),
    CreditCardSpec(R.string.credits_previews_title, R.string.credits_previews_body),
    CreditCardSpec(R.string.credits_enrichment_title, R.string.credits_enrichment_body),
    CreditCardSpec(R.string.credits_supertonic_title, R.string.credits_supertonic_body),
    CreditCardSpec(R.string.credits_pocket_title, R.string.credits_pocket_body),
    CreditCardSpec(R.string.credits_oss_title, R.string.credits_oss_body)
)

@Composable
fun CreditsLicensesTab() {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = stringResource(R.string.credits_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        CREDIT_ITEMS.forEach { item ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = stringResource(item.titleRes),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(item.bodyRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
