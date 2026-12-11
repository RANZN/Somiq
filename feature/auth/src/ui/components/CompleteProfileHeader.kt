package com.ranjan.somiq.auth.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.app_name
import com.ranjan.somiq.core.resources.create_your_account
import com.ranjan.somiq.core.resources.sign_up
import org.jetbrains.compose.resources.stringResource

@Composable
fun CompleteProfileHeader(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(Res.string.sign_up),
            style = MaterialTheme.typography.headlineLarge
        )
        Text(
            text = stringResource(Res.string.app_name),
            style = MaterialTheme.typography.headlineLarge.copy(fontSize = 16.sp)
        )
        Text(
            text = stringResource(Res.string.create_your_account),
            style = MaterialTheme.typography.headlineMedium
        )
    }
}

@Preview
@Composable
private fun CompleteProfileHeaderPreview() {
    CompleteProfileHeader()
}
