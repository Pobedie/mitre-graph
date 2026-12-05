package com.pobedie.attackgraph.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import attackgraph.shared.generated.resources.Res
import attackgraph.shared.generated.resources.add_host_content_desc
import attackgraph.shared.generated.resources.delete_host_content_desc
import attackgraph.shared.generated.resources.hosts_title
import attackgraph.shared.generated.resources.next_host_content_desc
import attackgraph.shared.generated.resources.previous_host_content_desc
import attackgraph.shared.generated.resources.software_host_name
import com.pobedie.attackgraph.core.entity.Host

import com.pobedie.attackgraph.ui.theme.DeleteIconColor
import com.pobedie.attackgraph.ui.theme.DisabledContentColor
import com.pobedie.attackgraph.ui.theme.HostItemSelectionBackground
import com.pobedie.attackgraph.ui.theme.HostZoneBackground
import com.pobedie.attackgraph.ui.theme.PrimaryTextColor
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun HostPanel(
    hosts: List<Host>,
    currentHostIndex: Int,
    onPreviousHost: () -> Unit,
    onAddHost: () -> Unit,
    onNextHost: () -> Unit,
    onDeleteHost: (String) -> Unit,
    content: @Composable ColumnScope.(Host) -> Unit
) {
    val host = hosts.getOrNull(currentHostIndex)
    Column(
        modifier = Modifier.widthIn(min = 150.dp, max = 400.dp)
            .background(HostZoneBackground)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(Res.string.hosts_title),
            style = MaterialTheme.typography.titleLarge,
            color = PrimaryTextColor
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            val canGoBack = currentHostIndex > 0
            IconButton(onClick = onPreviousHost, enabled = canGoBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(Res.string.previous_host_content_desc),
                    tint = if (canGoBack) PrimaryTextColor else DisabledContentColor
                )
            }
            val hostNumber = if (host == null) 0 else currentHostIndex + 1
            Text(
                text = "$hostNumber / ${hosts.size}",
                modifier = Modifier.padding(horizontal = 8.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = PrimaryTextColor
            )
            if (host == null || currentHostIndex == hosts.lastIndex) {
                IconButton(onClick = onAddHost, enabled = host != null) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(Res.string.add_host_content_desc),
                        tint = if (host != null) PrimaryTextColor else DisabledContentColor
                    )
                }
            } else {
                IconButton(onClick = onNextHost) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = stringResource(Res.string.next_host_content_desc),
                        tint = PrimaryTextColor
                    )
                }
            }
            if (host != null && hosts.size > 1) {
                IconButton(onClick = { onDeleteHost(host.id) }) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(Res.string.delete_host_content_desc),
                        tint = DeleteIconColor
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        if (host != null) content(host)
    }
}

@Composable
internal fun HostCard(
    name: String,
    onNameChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit
) {
    val nameLabel = stringResource(Res.string.software_host_name)
    Column(
        modifier = modifier.padding(vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(HostItemSelectionBackground)
    ) {
        BasicTextField(
            value = name,
            onValueChange = onNameChange,
            textStyle = MaterialTheme.typography.titleMedium.copy(
                color = PrimaryTextColor,
                fontWeight = FontWeight.Bold
            ),
            modifier = Modifier.padding(12.dp).semantics { contentDescription = nameLabel }
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}
