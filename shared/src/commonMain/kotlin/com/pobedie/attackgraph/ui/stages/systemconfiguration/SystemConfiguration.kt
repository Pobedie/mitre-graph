package com.pobedie.attackgraph.ui.stages.systemconfiguration

import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import attackgraph.shared.generated.resources.Res
import attackgraph.shared.generated.resources.dm_error_cancel
import attackgraph.shared.generated.resources.software_all_filter_values
import attackgraph.shared.generated.resources.software_assign_label
import attackgraph.shared.generated.resources.software_assigned_label
import attackgraph.shared.generated.resources.software_catalog_empty
import attackgraph.shared.generated.resources.software_clear_filters
import attackgraph.shared.generated.resources.software_filter_no_options
import attackgraph.shared.generated.resources.software_filter_search
import attackgraph.shared.generated.resources.software_no_results
import attackgraph.shared.generated.resources.software_none_assigned
import attackgraph.shared.generated.resources.software_os_filter
import attackgraph.shared.generated.resources.software_platform_filter
import attackgraph.shared.generated.resources.software_remove_label
import attackgraph.shared.generated.resources.software_search_label
import attackgraph.shared.generated.resources.software_type_filter
import attackgraph.shared.generated.resources.software_unnamed
import attackgraph.shared.generated.resources.software_unspecified
import attackgraph.shared.generated.resources.software_vendor_filter
import attackgraph.shared.generated.resources.software_version_label
import attackgraph.shared.generated.resources.system_configuration_continue
import attackgraph.shared.generated.resources.system_configuration_title
import com.pobedie.attackgraph.core.entity.VulnerableSoftware
import com.pobedie.attackgraph.core.entity.isOperatingSystem
import com.pobedie.attackgraph.core.entity.isCompatibleWithHostOperatingSystem
import com.pobedie.attackgraph.core.entity.operatingSystems
import com.pobedie.attackgraph.core.entity.productKey
import com.pobedie.attackgraph.core.entity.variantKey
import com.pobedie.attackgraph.ui.HostModel
import com.pobedie.attackgraph.ui.SystemConfigurationViewState
import com.pobedie.attackgraph.ui.components.HostCard
import com.pobedie.attackgraph.ui.components.HostPanel
import com.pobedie.attackgraph.ui.theme.DeleteIconColor
import com.pobedie.attackgraph.ui.theme.PrimaryTextColor
import com.pobedie.attackgraph.ui.theme.SecondaryTextColor
import com.pobedie.attackgraph.ui.theme.TechniqueInHostBackground
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SystemConfiguration(
    viewModel: SystemConfigurationViewModel,
    state: SystemConfigurationViewState,
    hosts: HostModel,
    onContinue: () -> Unit,
) {
    val host = state.hosts.getOrNull(state.currentHostIndex)
    val hostOperatingSystem = host?.software?.lastOrNull(VulnerableSoftware::isOperatingSystem)?.name?.trim()
    val catalog = state.softwareCatalog
    val catalogScrollState = rememberLazyListState()
    var query by remember { mutableStateOf("") }
    var filters by remember(catalog) { mutableStateOf(emptyMap<SoftwareFilter, String>()) }
    val options = remember(catalog) {
        SoftwareFilter.entries.associateWith { filter ->
            catalog.flatMap(filter.values).filter { it.isNotBlank() }
                .distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)
        }
    }
    val results = remember(catalog, query, filters, hostOperatingSystem) {
        groupSoftwareProducts(filterSoftware(catalog, query, filters, hostOperatingSystem))
    }
    var selectedProduct by remember(host?.id, catalog) { mutableStateOf<List<VulnerableSoftware>?>(null) }

    val product = selectedProduct
    if (host != null && product != null) {
        SoftwareVariantDialog(
            product = product,
            operatingSystemFilter = filters[SoftwareFilter.OperatingSystem],
            hostOperatingSystem = hostOperatingSystem,
            assigned = host.software,
            onDismiss = { selectedProduct = null },
            onAssign = { software ->
                viewModel.assignSoftwareToHost(host.id, software)
                selectedProduct = null
            }
        )
    }

    Row(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.weight(2f).fillMaxHeight().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(Res.string.system_configuration_title), style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(Res.string.software_search_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftwareFilter.entries.forEach { filter ->
                    val filterOptions = options.getValue(filter)
                    if (filter == SoftwareFilter.Platform && filterOptions.isEmpty()) return@forEach
                    val followsHost = filter == SoftwareFilter.OperatingSystem && hostOperatingSystem != null
                    SoftwareFilterMenu(
                        label = stringResource(filter.label),
                        options = filterOptions,
                        selected = if (followsHost) hostOperatingSystem else filters[filter],
                        enabled = !followsHost,
                        onSelect = { value ->
                            filters = if (value == null) filters - filter else filters + (filter to value)
                        }
                    )
                }
                if (query.isNotEmpty() || filters.isNotEmpty()) {
                    TextButton(onClick = {
                        query = ""
                        filters = emptyMap()
                    }) {
                        Text(stringResource(Res.string.software_clear_filters))
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(end = 12.dp),
                    state = catalogScrollState
                ) {
                    if (results.isEmpty()) {
                        item {
                            Text(
                                stringResource(
                                    if (catalog.isEmpty()) Res.string.software_catalog_empty else Res.string.software_no_results
                                ),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    items(results.values.toList()) { variants ->
                        val software = variants.first()
                        Column(
                            modifier = Modifier.fillMaxWidth()
                                .clickable(enabled = host != null, role = Role.Button) { selectedProduct = variants }
                                .padding(horizontal = 8.dp, vertical = 12.dp)
                        ) {
                            Text(softwareProductName(software), style = MaterialTheme.typography.bodyLarge)
                            if (software.vendor.isNotBlank()) {
                                Text(software.vendor, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        HorizontalDivider()
                    }
                }
                if (catalogScrollState.canScrollForward || catalogScrollState.canScrollBackward) {
                    val thumbColor = MaterialTheme.colorScheme.onSurface
                    VerticalScrollbar(
                        adapter = rememberScrollbarAdapter(catalogScrollState),
                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                        style = ScrollbarStyle(
                            minimalHeight = 16.dp,
                            thickness = 8.dp,
                            shape = RoundedCornerShape(4.dp),
                            hoverDurationMillis = 300,
                            unhoverColor = thumbColor.copy(alpha = 0.45f),
                            hoverColor = thumbColor.copy(alpha = 0.75f)
                        )
                    )
                }
            }
            Button(
                onClick = onContinue,
                enabled = state.isFoundVulnerabilitiesStageAvailable && host != null,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text(stringResource(Res.string.system_configuration_continue))
            }
        }

        HostPanel(
            hosts = state.hosts,
            currentHostIndex = state.currentHostIndex,
            onPreviousHost = hosts::previousHost,
            onAddHost = hosts::addHost,
            onNextHost = hosts::nextHost,
            onDeleteHost = hosts::deleteHost,
        ) { currentHost ->
            HostCard(
                name = currentHost.name,
                onNameChange = { hosts.updateHostName(currentHost.id, it) },
                modifier = Modifier.weight(1f)
            ) {
                if (currentHost.software.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(Res.string.software_none_assigned),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SecondaryTextColor
                        )
                    }
                }
                items(currentHost.software) { software ->
                    SoftwareInHost(
                        software = software,
                        onDelete = { viewModel.removeSoftwareFromHost(currentHost.id, software) }
                    )
                }
            }
        }
    }
}

internal enum class SoftwareFilter(
    val label: StringResource,
    val values: (VulnerableSoftware) -> List<String>
) {
    Vendor(Res.string.software_vendor_filter, { listOf(it.vendor) }),
    Platform(Res.string.software_platform_filter, { listOf(it.platform) }),
    OperatingSystem(Res.string.software_os_filter, VulnerableSoftware::operatingSystems),
    Type(Res.string.software_type_filter, VulnerableSoftware::type)
}

internal fun filterSoftware(
    catalog: List<VulnerableSoftware>,
    query: String,
    filters: Map<SoftwareFilter, String>,
    hostOperatingSystem: String? = null
): List<VulnerableSoftware> {
    val search = query.trim()
    val manualFilters = if (hostOperatingSystem == null) filters else filters - SoftwareFilter.OperatingSystem
    return catalog.filter { software ->
        (hostOperatingSystem == null || software.isOperatingSystem() ||
            software.operatingSystems().any { it.isCompatibleWithHostOperatingSystem(hostOperatingSystem) }) &&
            manualFilters.all { (filter, selection) -> selection in filter.values(software) } &&
            (search.isEmpty() || software.matchesSearch(search))
    }
}

private fun VulnerableSoftware.matchesSearch(query: String): Boolean =
    (listOf(name, vendor, version, platform, os) + type).any { it.contains(query, ignoreCase = true) }

@Composable
private fun SoftwareFilterMenu(
    label: String,
    options: List<String>,
    selected: String?,
    includeAll: Boolean = true,
    enabled: Boolean = true,
    onSelect: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var search by remember(expanded) { mutableStateOf("") }
    Column {
        OutlinedButton(
            onClick = { expanded = true },
            enabled = enabled && options.isNotEmpty(),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                if (selected == null) label else "$label: ${softwareOptionLabel(selected)}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        DropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(min = 240.dp, max = 360.dp),
            properties = PopupProperties(focusable = true)
        ) {
            val searchFocus = remember { FocusRequester() }
            val optionScroll = rememberScrollState()
            val unspecified = stringResource(Res.string.software_unspecified)
            val query = search.trim()
            val visibleOptions = remember(options, query, unspecified) {
                options.filter { it.ifBlank { unspecified }.contains(query, ignoreCase = true) }
            }
            LaunchedEffect(Unit) { searchFocus.requestFocus() }
            LaunchedEffect(query) { optionScroll.scrollTo(0) }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text(stringResource(Res.string.software_filter_search, label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .focusRequester(searchFocus)
            )
            Column(Modifier.fillMaxWidth().heightIn(max = 240.dp).verticalScroll(optionScroll)) {
                if (includeAll) {
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.software_all_filter_values)) },
                        onClick = {
                            onSelect(null)
                            expanded = false
                        }
                    )
                }
                visibleOptions.forEach { value ->
                    DropdownMenuItem(
                        text = { Text(softwareOptionLabel(value)) },
                        onClick = {
                            onSelect(value)
                            expanded = false
                        }
                    )
                }
                if (visibleOptions.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.software_filter_no_options),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SoftwareVariantDialog(
    product: List<VulnerableSoftware>,
    operatingSystemFilter: String?,
    hostOperatingSystem: String?,
    assigned: List<VulnerableSoftware>,
    onDismiss: () -> Unit,
    onAssign: (VulnerableSoftware) -> Unit
) {
    val variants = remember(product, operatingSystemFilter, hostOperatingSystem) {
        softwareVariants(product, operatingSystemFilter, hostOperatingSystem)
    }
    val firstVariant = variants.firstOrNull() ?: return
    var selected by remember(variants) { mutableStateOf(firstVariant) }
    val isOperatingSystem = product.any(VulnerableSoftware::isOperatingSystem)
    val forOperatingSystem = if (isOperatingSystem) variants else variants.filter { it.os == selected.os }
    val platforms = forOperatingSystem.map { it.platform }.distinct()
    val forPlatform = forOperatingSystem.filter { it.platform == selected.platform }
    val isAssigned = assigned.any {
        it.productKey() == selected.productKey() && it.variantKey() == selected.variantKey()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(softwareProductName(selected)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isOperatingSystem) {
                    SoftwareFilterMenu(
                        label = stringResource(Res.string.software_os_filter),
                        options = variants.map { it.os }.distinct(),
                        selected = selected.os,
                        includeAll = false,
                        onSelect = { os -> selected = variants.first { it.os == os } }
                    )
                }
                if (platforms.any(String::isNotBlank)) {
                    SoftwareFilterMenu(
                        label = stringResource(Res.string.software_platform_filter),
                        options = platforms,
                        selected = selected.platform,
                        includeAll = false,
                        onSelect = { platform ->
                            selected = forOperatingSystem.first { it.platform == platform }
                        }
                    )
                }
                SoftwareFilterMenu(
                    label = stringResource(Res.string.software_version_label),
                    options = forPlatform.map { it.version }.distinct(),
                    selected = selected.version,
                    includeAll = false,
                    onSelect = { version -> selected = forPlatform.first { it.version == version } }
                )
            }
        },
        confirmButton = {
            Button(onClick = { onAssign(selected) }, enabled = !isAssigned) {
                Text(stringResource(if (isAssigned) Res.string.software_assigned_label else Res.string.software_assign_label))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.dm_error_cancel)) }
        }
    )
}

internal fun groupSoftwareProducts(catalog: List<VulnerableSoftware>) =
    catalog.groupBy(VulnerableSoftware::productKey)

internal fun softwareVariants(
    product: List<VulnerableSoftware>,
    operatingSystem: String? = null,
    hostOperatingSystem: String? = null
): List<VulnerableSoftware> = product
    .flatMap { software ->
        val operatingSystems = software.operatingSystems()
        val matchingSystems = when {
            hostOperatingSystem == null -> operatingSystems.filter { operatingSystem == null || it == operatingSystem }
            software.isOperatingSystem() -> operatingSystems
            else -> operatingSystems.filter { it.isCompatibleWithHostOperatingSystem(hostOperatingSystem) }
        }
        matchingSystems.map { os -> software.copy(os = os) }
    }
    .distinctBy(VulnerableSoftware::variantKey)
    .sortedWith(
        compareByDescending<VulnerableSoftware, String>(versionOrder) { it.version }
            .thenByDescending(versionOrder) { it.os }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.platform }
    )

private val versionNumber = Regex("[0-9]+")
private val versionOrder = Comparator<String> { left, right ->
    val leftNumbers = versionNumber.findAll(left).map { it.value.toBigInteger() }.toList()
    val rightNumbers = versionNumber.findAll(right).map { it.value.toBigInteger() }.toList()
    val leftRightOrder = compareValues(left.isNotBlank(), right.isNotBlank())
    if (leftRightOrder != 0) return@Comparator leftRightOrder

    for (index in 0 until minOf(leftNumbers.size, rightNumbers.size)) {
        val order = leftNumbers[index].compareTo(rightNumbers[index])
        if (order != 0) return@Comparator order
    }
    compareValues(leftNumbers.size, rightNumbers.size).takeIf { it != 0 }
        ?: String.CASE_INSENSITIVE_ORDER.compare(left, right)
}

@Composable
private fun softwareOptionLabel(value: String): String =
    value.ifBlank { stringResource(Res.string.software_unspecified) }

@Composable
private fun softwareProductName(software: VulnerableSoftware): String =
    software.name.ifBlank { stringResource(Res.string.software_unnamed) }

@Composable
private fun SoftwareInHost(software: VulnerableSoftware, onDelete: () -> Unit) {
    val name = softwareName(software)
    Column(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(TechniqueInHostBackground)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = PrimaryTextColor,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(24.dp)) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(Res.string.software_remove_label, name),
                    tint = DeleteIconColor
                )
            }
        }
        val details = (listOf(software.vendor, software.platform, software.os) + software.type)
            .filter { it.isNotBlank() }
        if (details.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = details.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryTextColor
            )
        }
    }
}

@Composable
internal fun softwareName(software: VulnerableSoftware): String {
    val name = softwareProductName(software)
    return listOf(name, software.version).filter { it.isNotBlank() }.joinToString(" ")
}
