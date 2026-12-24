package com.mks.hackerspaces.ui.detail

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import com.mks.hackerspaces.R
import com.mks.hackerspaces.WidgetPinnedReceiver
import com.mks.hackerspaces.data.model.Contact
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.data.model.SpaceApi
import com.mks.hackerspaces.ui.SpaceViewModel
import com.mks.hackerspaces.ui.components.BellButton
import com.mks.hackerspaces.ui.components.FavoriteButton
import com.mks.hackerspaces.ui.components.SpaceStatusIcon
import com.mks.hackerspaces.ui.dataAge
import com.mks.hackerspaces.data.catalog.coordinates
import com.mks.hackerspaces.ui.label
import com.mks.hackerspaces.ui.markerState
import com.mks.hackerspaces.ui.relativeTime
import com.mks.hackerspaces.ui.rememberBell
import com.mks.hackerspaces.ui.since
import com.mks.hackerspaces.ui.theme.PanelShape
import com.mks.hackerspaces.ui.theme.Space4
import com.mks.hackerspaces.ui.theme.statusColors

/** Opens a URI that already passed [safeUri] or was built by the app. */
internal fun openUri(context: Context, uri: String) {
    val action = if (uri.startsWith("tel:")) Intent.ACTION_DIAL else Intent.ACTION_VIEW
    try {
        context.startActivity(Intent(action, uri.toUri()))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, R.string.no_app_for_link, Toast.LENGTH_SHORT).show()
    } catch (e: SecurityException) {
        Toast.makeText(context, R.string.no_app_for_link, Toast.LENGTH_SHORT).show()
    }
}

/** A line of the detail screen: something published, and where it leads if it can be opened. */
private data class Entry(val title: String, val text: String? = null, val uri: String? = null, val onClick: (() -> Unit)? = null)

private val Contact.entries: List<Pair<ContactKind, String>>
    get() = listOf(
        ContactKind.EMAIL to email, ContactKind.PHONE to phone, ContactKind.MATRIX to matrix,
        ContactKind.MASTODON to mastodon, ContactKind.IRC to irc, ContactKind.MAILING_LIST to mailingList,
        ContactKind.TELEGRAM to telegram, ContactKind.DISCORD to discord, ContactKind.XMPP to xmpp,
        ContactKind.TWITTER to twitter, ContactKind.FACEBOOK to facebook, ContactKind.INSTAGRAM to instagram,
    ).mapNotNull { (kind, value) -> value?.let { kind to it } }

private val ContactKind.label: Int
    get() = when (this) {
        ContactKind.EMAIL -> R.string.contact_email
        ContactKind.PHONE -> R.string.contact_phone
        ContactKind.MATRIX -> R.string.contact_matrix
        ContactKind.MASTODON -> R.string.contact_mastodon
        ContactKind.IRC -> R.string.contact_irc
        ContactKind.MAILING_LIST -> R.string.contact_ml
        ContactKind.TELEGRAM -> R.string.contact_telegram
        ContactKind.DISCORD -> R.string.contact_discord
        ContactKind.XMPP -> R.string.contact_xmpp
        ContactKind.TWITTER -> R.string.contact_twitter
        ContactKind.FACEBOOK -> R.string.contact_facebook
        ContactKind.INSTAGRAM -> R.string.contact_instagram
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpaceDetailScreen(space: Space, viewModel: SpaceViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val bell = rememberBell(viewModel)
    val favorites by viewModel.favorites.collectAsState(initial = emptySet<String>())
    val refreshing by viewModel.isRefreshingDetail.collectAsState()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(space.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    FavoriteButton(space.name, space.url in favorites) { viewModel.toggleFavorite(space.url) }
                    // Without status there is nothing to notify or to put in a widget
                    if (space.publishesStatus) {
                        BellButton(space.name, bell.isOn(space.url)) { bell.toggle(space.url) }
                        WidgetMenu(space)
                    }
                },
            )
        },
    ) { padding ->
        val content: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                DetailContent(space, viewModel)
            }
        }
        if (space.publishesStatus) {
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = { viewModel.refreshDetail(space.url) },
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) { content() }
        } else {
            Box(Modifier.padding(padding).fillMaxSize()) { content() }
        }
    }
}

@Composable
private fun WidgetMenu(space: Space) {
    val context = LocalContext.current
    if (!WidgetPinnedReceiver.isPinningSupported(context)) return
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Default.Widgets, contentDescription = stringResource(R.string.widget_add))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(false to R.string.widget_status, true to R.string.widget_icon).forEach { (minimal, label) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    onClick = {
                        open = false
                        WidgetPinnedReceiver.requestPin(context, space, minimal)
                    },
                )
            }
        }
    }
}

@Composable
private fun DetailContent(space: Space, viewModel: SpaceViewModel) {
    val data = space.data
    val known by viewModel.allSpaces.collectAsState()
    val contacts = data?.contact?.entries.orEmpty().map { (kind, value) ->
        Entry(stringResource(kind.label), value, contactUri(kind, value))
    }
    val links = data?.links.orEmpty().map { Entry(it.name ?: it.url, it.description ?: it.url.takeIf { _ -> it.name != null }, safeUri(it.url)) }
    val feeds = listOfNotNull(
        data?.feeds?.calendar?.let { R.string.feed_calendar to it },
        data?.feeds?.blog?.let { R.string.feed_blog to it },
        data?.feeds?.wiki?.let { R.string.feed_wiki to it },
    ).map { (label, feed) -> Entry(stringResource(label), feed.url, safeUri(feed.url)) }
    val cams = data?.cams.orEmpty().mapIndexed { index, url ->
        Entry(stringResource(R.string.camera_n, index + 1), url, safeUri(url))
    }
    val plans = data?.membershipPlans.orEmpty().map { plan ->
        val price = listOfNotNull(
            plan.value?.let { java.text.NumberFormat.getNumberInstance().format(it) },
            plan.currency,
            plan.billingInterval?.let { "/ $it" },
        ).joinToString(" ")
        Entry(plan.name ?: price, listOfNotNull(price.takeIf { plan.name != null }, plan.description).joinToString("\n").ifEmpty { null })
    }
    val projects = data?.projects.orEmpty().map { Entry(it.removePrefix("https://").removePrefix("http://").trimEnd('/'), uri = safeUri(it)) }
    val linked = data?.linkedSpaces.orEmpty().mapNotNull { link ->
        val inApp = known?.firstOrNull { it.url == link.endpoint }
        val title = inApp?.name ?: link.website ?: link.endpoint ?: return@mapNotNull null
        if (inApp != null) Entry(title, onClick = { viewModel.selectSpace(inApp.url) })
        else Entry(title, uri = safeUri(link.website))
    }
    val events = data?.events.orEmpty().filter { it.name != null }.sortedByDescending { it.timestamp ?: 0 }.map { event ->
        val time = event.timestamp?.let { relativeTime(it * 1000) }
        Entry(
            listOfNotNull(event.name, event.type).joinToString(" · "),
            listOfNotNull(time, event.extra).joinToString(" · ").ifEmpty { null },
        )
    }
    val sections = listOf(
        R.string.section_contact to contacts,
        R.string.section_links to links,
        R.string.section_feeds to feeds,
        R.string.section_cams to cams,
        R.string.section_memberships to plans,
        R.string.section_projects to projects,
        R.string.section_linked to linked,
        R.string.section_events to events,
    ).filter { it.second.isNotEmpty() }
    val readings = data?.sensors?.let { sensorReadings(it) }.orEmpty()

    LazyColumn(
        modifier = Modifier.widthIn(max = 640.dp).fillMaxSize(),
        contentPadding = PaddingValues(bottom = Space4.xxl),
    ) {
        item { StatusHero(space) }
        item { Place(space) }
        item { About(space) }
        if (readings.isNotEmpty()) {
            item { SectionTitle(R.string.section_sensors) }
            item { Readings(readings) }
        }
        sections.forEach { (title, entries) ->
            item { SectionTitle(title) }
            entries.forEach { entry -> item { EntryRow(entry) } }
        }
        item { SectionTitle(R.string.section_source) }
        if (space.publishesStatus) item { EntryRow(Entry(stringResource(R.string.source_spaceapi), space.url, safeUri(space.url))) }
        space.lab?.let { lab ->
            item { EntryRow(Entry(stringResource(R.string.source_fablabs), lab.page, safeUri(lab.page))) }
        }
    }
}

/** What fablabs.io says about the place, as plain text. */
@Composable
private fun About(space: Space) {
    val lab = space.lab ?: return
    val paragraphs = listOfNotNull(lab.blurb, lab.description).distinct()
    if (paragraphs.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(horizontal = Space4.l), verticalArrangement = Arrangement.spacedBy(Space4.s)) {
        SectionTitle(R.string.section_about, Modifier)
        paragraphs.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

/** The answer to "is it open?", first and biggest. */
@Composable
private fun StatusHero(space: Space) {
    val state = space.markerState
    val colors = MaterialTheme.statusColors
    val tone = when (state) {
        com.mks.hackerspaces.ui.MarkerState.OPEN -> colors.open
        com.mks.hackerspaces.ui.MarkerState.CLOSED -> colors.closed
        com.mks.hackerspaces.ui.MarkerState.NO_STATUS -> colors.listed
        else -> colors.unknown
    }
    Surface(
        color = tone.container,
        contentColor = tone.onContainer,
        shape = PanelShape,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space4.l, vertical = Space4.s),
    ) {
        Column(Modifier.padding(Space4.l), verticalArrangement = Arrangement.spacedBy(Space4.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SpaceStatusIcon(space, size = 56.dp)
                Spacer(Modifier.width(Space4.l))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(state.label),
                        style = if (space.publishesStatus) MaterialTheme.typography.displaySmall
                        else MaterialTheme.typography.headlineSmall,
                    )
                    since(space)?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                }
                webImage(space.data?.logo)?.let {
                    AsyncImage(
                        model = it,
                        contentDescription = stringResource(R.string.logo_of, space.name),
                        modifier = Modifier.size(64.dp),
                    )
                }
            }
            space.data?.state?.message?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
            space.data?.state?.triggerPerson?.let {
                Text(stringResource(R.string.triggered_by, it), style = MaterialTheme.typography.bodyMedium)
            }
            Text(dataAge(space), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Place(space: Space) {
    val context = LocalContext.current
    val data: SpaceApi = space.data ?: return
    val location = data.location
    val position = space.coordinates
    val website = safeUri(data.website)
    Column(Modifier.fillMaxWidth().padding(horizontal = Space4.l), verticalArrangement = Arrangement.spacedBy(Space4.xs)) {
        location?.address?.let { Text(it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = Space4.s)) }
        location?.hint?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        location?.areas.orEmpty().forEach { area ->
            val size = area.squareMeters?.let { stringResource(R.string.area_size, java.text.NumberFormat.getIntegerInstance().format(it)) }
            val text = listOfNotNull(area.name, size, area.description).joinToString(" · ")
            if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.bodySmall)
        }
        location?.timezone?.let { Text(stringResource(R.string.timezone, it), style = MaterialTheme.typography.labelSmall) }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space4.s),
            verticalArrangement = Arrangement.spacedBy(Space4.s),
            modifier = Modifier.padding(top = Space4.xs),
        ) {
            if (position != null) {
                Button(onClick = { openUri(context, geoUri(position.lat, position.lon, space.name)) }) {
                    Icon(Icons.Default.Directions, contentDescription = null, modifier = Modifier.padding(end = Space4.s))
                    Text(stringResource(R.string.directions))
                }
            }
            if (website != null) {
                FilledTonalButton(onClick = { openUri(context, website) }) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.padding(end = Space4.s))
                    Text(stringResource(R.string.website))
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: Int, modifier: Modifier = Modifier.padding(horizontal = Space4.l)) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = Space4.xl, bottom = Space4.xs).semantics { heading() },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Readings(readings: List<Reading>) {
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = Space4.l),
        horizontalArrangement = Arrangement.spacedBy(Space4.s),
        verticalArrangement = Arrangement.spacedBy(Space4.s),
    ) {
        readings.forEach { reading ->
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium) {
                // One node for TalkBack: "Temperature, 21 °C, Lab"
                Column(
                    Modifier.widthIn(min = 132.dp, max = 280.dp).semantics(mergeDescendants = true) {}.padding(Space4.m)
                ) {
                    Text(stringResource(reading.kind.label), style = MaterialTheme.typography.bodySmall)
                    val value = reading.locked?.let { stringResource(if (it) R.string.door_locked else R.string.door_unlocked) }
                        ?: reading.value?.let {
                            if (reading.kind == SensorKind.BEVERAGES && it.all { c -> !c.isLetter() }) stringResource(R.string.unit_bottles, it) else it
                        }
                    value?.let { Text(it, style = MaterialTheme.typography.titleLarge.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)) }
                    if (reading.names.isNotEmpty()) Text(reading.names.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
                    reading.where?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}

@Composable
private fun EntryRow(entry: Entry) {
    val context = LocalContext.current
    val action = entry.onClick ?: entry.uri?.let { uri -> { openUri(context, uri) } }
    val label = action?.let { stringResource(R.string.open_action, entry.title) }
    ListItem(
        headlineContent = { Text(entry.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = entry.text?.let { { Text(it, maxLines = 3, overflow = TextOverflow.Ellipsis) } },
        trailingContent = entry.uri?.let { { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) } },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = if (action != null) Modifier.clickable(onClickLabel = label, onClick = action) else Modifier,
    )
}
