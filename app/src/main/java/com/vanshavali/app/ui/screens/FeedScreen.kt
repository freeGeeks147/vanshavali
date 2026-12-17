@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.vanshavali.app.ui.screens

import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vanshavali.app.R
import com.vanshavali.app.feed.Comment
import com.vanshavali.app.feed.Post
import com.vanshavali.app.feed.PostKind
import com.vanshavali.app.feed.Reactions
import com.vanshavali.app.ui.FamilyViewModel
import com.vanshavali.app.ui.FeedViewModel
import com.vanshavali.app.ui.Share
import com.vanshavali.app.ui.components.Initials
import com.vanshavali.app.ui.components.relationWord
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.kinship.Relationship
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Person
import kotlinx.coroutines.flow.map

/** The family's news: what relatives share, who joined, and today's birthdays and anniversaries. */
@Composable
fun FeedScreen(
    vm: FamilyViewModel,
    feedVm: FeedViewModel,
    snackbar: SnackbarHostState,
    bottomBar: @Composable () -> Unit,
    onCompose: () -> Unit,
    onComments: (String) -> Unit,
    onOpenPerson: (Long) -> Unit,
    onShowQr: () -> Unit,
) {
    val posts by feedVm.posts.collectAsStateWithLifecycle()
    val available by feedVm.available.collectAsStateWithLifecycle()
    val graph by vm.graph.collectAsStateWithLifecycle()
    val relations by vm.relationsToMe.collectAsStateWithLifecycle()
    val example by vm.exampleMode.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Looking at the news: nothing is new any more (also when new posts arrive while looking).
    LaunchedEffect(posts) { feedVm.markSeen() }
    LaunchedEffect(feedVm) { feedVm.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(if (example) R.string.example_news else R.string.family_news)) }) },
        bottomBar = bottomBar,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        FeedContent(
            modifier = Modifier.padding(padding),
            posts = posts,
            available = available,
            graph = graph ?: FamilyGraph.EMPTY,
            relations = relations,
            myUid = feedVm.myUid,
            photoOf = feedVm::photo,
            onCompose = onCompose,
            onReact = feedVm::react,
            onComments = { onComments(it.id) },
            onWish = { post ->
                val wish = wishText(context, post, graph ?: FamilyGraph.EMPTY)
                if (post.reactions[feedVm.myUid] == null) feedVm.react(post, if (post.kind == PostKind.REMEMBRANCE) "🙏" else "🎉")
                feedVm.comment(post.id, wish, vm.myName())
            },
            onWhatsApp = { person, post ->
                Share.whatsApp(context, person.phone, wishText(context, post, graph ?: FamilyGraph.EMPTY))
            },
            onOpenPerson = onOpenPerson,
            onDelete = { feedVm.deletePost(it.id) },
            onShowQr = onShowQr,
        )
    }
}

private fun wishText(context: android.content.Context, post: Post, graph: FamilyGraph): String {
    val first = graph[post.personIds.firstOrNull() ?: -1]?.givenName.orEmpty()
    return when (post.kind) {
        PostKind.BIRTHDAY -> context.getString(R.string.wish_birthday_text, first)
        PostKind.WEDDING -> context.getString(R.string.wish_wedding_text)
        PostKind.REMEMBRANCE -> context.getString(R.string.wish_remember_text)
        else -> ""
    }
}

@Composable
fun FeedContent(
    modifier: Modifier = Modifier,
    posts: List<Post>?,
    available: Boolean,
    graph: FamilyGraph,
    relations: Map<Long, Relationship>,
    myUid: String,
    photoOf: suspend (String) -> ImageBitmap?,
    onCompose: () -> Unit,
    onReact: (Post, String) -> Unit,
    onComments: (Post) -> Unit,
    onWish: (Post) -> Unit,
    onWhatsApp: (Person, Post) -> Unit,
    onOpenPerson: (Long) -> Unit,
    onDelete: (Post) -> Unit,
    onShowQr: () -> Unit,
) {
    if (!available) {
        Column(
            modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Icon(painterResource(R.drawable.ic_news), null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.feed_not_shared), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
            Button(onClick = onShowQr) { Text(stringResource(R.string.show_my_qr)) }
        }
        return
    }
    if (posts == null) {
        Box(modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        return
    }
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "compose") { ComposeBar(onCompose) }
        if (posts.isEmpty()) {
            item(key = "empty") {
                Text(
                    stringResource(R.string.feed_empty),
                    Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(posts, key = { it.id }) { post ->
            PostCard(
                post = post, graph = graph, relations = relations, myUid = myUid, photoOf = photoOf,
                onReact = { onReact(post, it) }, onComments = { onComments(post) }, onWish = { onWish(post) },
                onWhatsApp = { onWhatsApp(it, post) }, onOpenPerson = onOpenPerson, onDelete = { onDelete(post) },
            )
        }
    }
}

/** "Share news with the family…" */
@Composable
private fun ComposeBar(onCompose: () -> Unit) {
    Surface(
        onClick = onCompose,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().height(56.dp),
    ) {
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.share_news_hint), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(painterResource(R.drawable.ic_photo), stringResource(R.string.add_photo), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun PostCard(
    post: Post,
    graph: FamilyGraph,
    relations: Map<Long, Relationship>,
    myUid: String,
    photoOf: suspend (String) -> ImageBitmap?,
    onReact: (String) -> Unit,
    onComments: (() -> Unit)?,
    onWish: () -> Unit,
    onWhatsApp: (Person) -> Unit,
    onOpenPerson: (Long) -> Unit,
    onDelete: () -> Unit,
) {
    val people = post.personIds.mapNotNull { graph[it] }
    val first = people.firstOrNull()
    val day = post.kind.isDay
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (day) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Who and when.
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (day) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface), Alignment.Center) {
                        Text(dayEmoji(post.kind), fontSize = 24.sp)
                    }
                } else {
                    val author = authorPerson(post, graph)
                    Initials(author, 44.dp)
                }
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(postTitle(post, people), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    val sub = postSubtitle(post)
                    Text(
                        listOfNotNull(sub, timeAgo(post.createdAt)).joinToString("  ·  "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (post.authorUid == myUid && post.kind == PostKind.NEWS) {
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more)) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = { menu = false; onDelete() })
                        }
                    }
                }
            }
            if (post.text.isNotBlank()) Text(post.text, style = MaterialTheme.typography.bodyLarge)
            if (post.hasPhoto) PostPhoto(post.id, photoOf)
            // The people it is about, with how they are related to the user.
            if (people.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    people.forEach { p -> PersonChip(p, relations[p.id], onClick = { onOpenPerson(p.id) }) }
                }
            }
            // Wishes on the day.
            if (day) {
                val mine = post.reactions[myUid]
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (mine == null) {
                        Button(onClick = onWish) { Text(stringResource(wishLabel(post.kind))) }
                    } else {
                        FilledTonalButton(onClick = {}, enabled = false) { Text(stringResource(R.string.wished)) }
                    }
                    val phone = first?.phone
                    if (post.kind != PostKind.REMEMBRANCE && first != null && first.isLiving && phone != null) {
                        OutlinedButton(onClick = { onWhatsApp(first) }) {
                            Icon(painterResource(R.drawable.ic_chat), null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.whatsapp))
                        }
                    }
                }
            }
            ReactionSummary(post)
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Reactions.ALL.forEach { emoji ->
                    val selected = post.reactions[myUid] == emoji
                    Surface(
                        onClick = { onReact(emoji) },
                        shape = RoundedCornerShape(18.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0f),
                        modifier = Modifier.padding(end = 2.dp),
                    ) {
                        Text(emoji, Modifier.padding(horizontal = 10.dp, vertical = 6.dp), fontSize = 20.sp)
                    }
                }
                Spacer(Modifier.weight(1f))
                if (onComments != null) {
                    TextButton(onClick = onComments) {
                        Icon(painterResource(R.drawable.ic_chat), null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when (post.commentCount) {
                                0 -> stringResource(R.string.comment)
                                1 -> stringResource(R.string.one_comment)
                                else -> stringResource(R.string.comments_count, post.commentCount)
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun dayEmoji(kind: PostKind) = when (kind) {
    PostKind.BIRTHDAY -> "🎂"
    PostKind.WEDDING -> "💐"
    else -> "🪔"
}

private fun wishLabel(kind: PostKind) = when (kind) {
    PostKind.BIRTHDAY -> R.string.wish_birthday
    PostKind.WEDDING -> R.string.wish_wedding
    else -> R.string.wish_remember
}

/** The writer of a post as a person (for the round initials), from their name. */
private fun authorPerson(post: Post, graph: FamilyGraph): Person {
    val parts = post.authorName.trim().split(" ", limit = 2)
    val known = graph.people.firstOrNull { it.displayName == post.authorName.trim() }
    return known ?: Person(givenName = parts.getOrElse(0) { "" }, surname = parts.getOrElse(1) { "" }, gender = Gender.UNKNOWN)
}

@Composable
private fun postTitle(post: Post, people: List<Person>): String {
    val a = people.getOrNull(0)?.displayName.orEmpty()
    val b = people.getOrNull(1)?.displayName.orEmpty()
    val author = post.authorName.ifBlank { stringResource(R.string.someone) }
    return when (post.kind) {
        PostKind.NEWS -> author
        PostKind.ADDED -> stringResource(R.string.post_added, author, a)
        PostKind.JOINED -> stringResource(R.string.post_joined, a.ifBlank { author })
        PostKind.BIRTHDAY -> stringResource(R.string.post_birthday, a)
        PostKind.WEDDING -> stringResource(R.string.post_wedding, a, b)
        PostKind.REMEMBRANCE -> stringResource(R.string.post_remember, a)
    }
}

@Composable
private fun postSubtitle(post: Post): String? {
    val years = post.years ?: return null
    return when (post.kind) {
        PostKind.BIRTHDAY -> stringResource(R.string.post_birthday_years, years)
        PostKind.WEDDING -> stringResource(R.string.post_wedding_years, years)
        else -> null
    }
}

@Composable
private fun timeAgo(at: Long): String {
    val now = System.currentTimeMillis()
    if (now - at < DateUtils.MINUTE_IN_MILLIS) return stringResource(R.string.just_now)
    return DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
}

@Composable
private fun ReactionSummary(post: Post) {
    if (post.reactions.isEmpty()) return
    val counts = post.reactions.values.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
    Text(
        counts.joinToString("   ") { (emoji, n) -> "$emoji $n" },
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun PersonChip(person: Person, relation: Relationship?, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Initials(person, 30.dp)
            Column(Modifier.padding(start = 8.dp)) {
                Text(person.displayName, style = MaterialTheme.typography.labelLarge)
                if (relation != null) {
                    Text(relationWord(relation), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun PostPhoto(postId: String, photoOf: suspend (String) -> ImageBitmap?) {
    val image by produceState<ImageBitmap?>(null, postId) { value = photoOf(postId) }
    val shape = RoundedCornerShape(12.dp)
    val img = image
    if (img == null) {
        Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant), Alignment.Center) {
            CircularProgressIndicator(Modifier.size(32.dp))
        }
    } else {
        Image(
            img, contentDescription = stringResource(R.string.photo),
            modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).clip(shape),
            contentScale = ContentScale.Fit,
        )
    }
}

// ---- Writing a post ----

@Composable
fun ComposePostScreen(vm: FamilyViewModel, feedVm: FeedViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val posting by feedVm.posting.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf("") }
    var photo by rememberSaveable { mutableStateOf<Uri?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) photo = uri }
    val preview by produceState<ImageBitmap?>(null, photo) {
        val uri = photo
        value = if (uri == null) null else runCatching { loadPreview(context, uri) }.getOrNull()
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.share_news)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.Close, stringResource(R.string.cancel)) } },
            )
        },
    ) { padding ->
        ComposeContent(
            modifier = Modifier.padding(padding),
            text = text,
            onText = { text = it.take(2000) },
            photo = preview,
            hasPhoto = photo != null,
            posting = posting,
            onPickPhoto = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onRemovePhoto = { photo = null },
            onPost = { feedVm.post(text, photo, vm.myName(), onDone = onBack) },
        )
    }
}

private fun loadPreview(context: android.content.Context, uri: Uri): ImageBitmap? {
    val resolver = context.contentResolver
    val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val scale = minOf(1f, 800f / maxOf(info.size.width, info.size.height))
            decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
        }
    } else {
        resolver.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 })
        }
    }
    return bitmap?.asImageBitmap()
}

@Composable
fun ComposeContent(
    modifier: Modifier = Modifier,
    text: String,
    onText: (String) -> Unit,
    photo: ImageBitmap?,
    hasPhoto: Boolean,
    posting: Boolean,
    onPickPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onPost: () -> Unit,
) {
    Column(modifier.fillMaxSize().imePadding()) {
        if (posting) LinearProgressIndicator(Modifier.fillMaxWidth())
        Column(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = text, onValueChange = onText,
                placeholder = { Text(stringResource(R.string.share_news_placeholder)) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            if (hasPhoto) {
                Box {
                    if (photo != null) {
                        Image(photo, stringResource(R.string.photo), Modifier.fillMaxWidth().heightIn(max = 320.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit)
                    } else {
                        Box(Modifier.fillMaxWidth().height(200.dp), Alignment.Center) { CircularProgressIndicator() }
                    }
                    IconButton(
                        onClick = onRemovePhoto,
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface),
                    ) { Icon(Icons.Filled.Close, stringResource(R.string.remove_photo)) }
                }
            } else {
                OutlinedButton(onClick = onPickPhoto, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(painterResource(R.drawable.ic_photo), null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.add_photo))
                }
            }
            Text(stringResource(R.string.share_news_who), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Button(
            onClick = onPost,
            enabled = !posting && (text.isNotBlank() || hasPhoto),
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp),
        ) { Text(stringResource(R.string.post)) }
    }
}

// ---- Comments ----

@Composable
fun CommentsScreen(vm: FamilyViewModel, feedVm: FeedViewModel, postId: String, onBack: () -> Unit, onOpenPerson: (Long) -> Unit) {
    val post by remember(postId) { feedVm.posts.map { list -> list?.firstOrNull { it.id == postId } } }.collectAsStateWithLifecycle(null)
    val comments by remember(postId) { feedVm.comments(postId) }.collectAsStateWithLifecycle(emptyList())
    val graph by vm.graph.collectAsStateWithLifecycle()
    val relations by vm.relationsToMe.collectAsStateWithLifecycle()
    val context = LocalContext.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.comments)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { padding ->
        val p = post
        if (p == null) {
            Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        CommentsContent(
            modifier = Modifier.padding(padding),
            post = p,
            comments = comments,
            graph = graph ?: FamilyGraph.EMPTY,
            relations = relations,
            myUid = feedVm.myUid,
            photoOf = feedVm::photo,
            onReact = { feedVm.react(p, it) },
            onWish = {
                val wish = wishText(context, p, graph ?: FamilyGraph.EMPTY)
                if (p.reactions[feedVm.myUid] == null) feedVm.react(p, if (p.kind == PostKind.REMEMBRANCE) "🙏" else "🎉")
                feedVm.comment(p.id, wish, vm.myName())
            },
            onWhatsApp = { person -> Share.whatsApp(context, person.phone, wishText(context, p, graph ?: FamilyGraph.EMPTY)) },
            onOpenPerson = onOpenPerson,
            onDeletePost = { feedVm.deletePost(p.id); onBack() },
            onSend = { feedVm.comment(p.id, it, vm.myName()) },
            onDeleteComment = { feedVm.deleteComment(p.id, it.id) },
        )
    }
}

@Composable
fun CommentsContent(
    modifier: Modifier = Modifier,
    post: Post,
    comments: List<Comment>,
    graph: FamilyGraph,
    relations: Map<Long, Relationship>,
    myUid: String,
    photoOf: suspend (String) -> ImageBitmap?,
    onReact: (String) -> Unit,
    onWish: () -> Unit,
    onWhatsApp: (Person) -> Unit,
    onOpenPerson: (Long) -> Unit,
    onDeletePost: () -> Unit,
    onSend: (String) -> Unit,
    onDeleteComment: (Comment) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    Column(modifier.fillMaxSize().imePadding()) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "post") {
                PostCard(
                    post, graph, relations, myUid, photoOf, onReact, onComments = null, onWish = onWish,
                    onWhatsApp = onWhatsApp, onOpenPerson = onOpenPerson, onDelete = onDeletePost,
                )
            }
            if (comments.isEmpty()) {
                item(key = "none") {
                    Text(
                        stringResource(R.string.no_comments), Modifier.fillMaxWidth().padding(16.dp),
                        textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(comments, key = { it.id }) { c -> CommentRow(c, graph, mine = c.authorUid == myUid, onDelete = { onDeleteComment(c) }) }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text, onValueChange = { text = it.take(1000) },
                placeholder = { Text(stringResource(R.string.write_comment)) },
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                maxLines = 4,
            )
            IconButton(onClick = { onSend(text); text = "" }, enabled = text.isNotBlank()) {
                Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.send), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun CommentRow(comment: Comment, graph: FamilyGraph, mine: Boolean, onDelete: () -> Unit) {
    val author = authorPerson(Post("", PostKind.NEWS, comment.authorUid, comment.authorName, createdAt = 0), graph)
    Row(verticalAlignment = Alignment.Top) {
        Initials(author, 36.dp)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.padding(start = 8.dp).weight(1f),
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        comment.authorName.ifBlank { stringResource(R.string.someone) },
                        style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f),
                    )
                    Text(timeAgo(comment.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(comment.text, style = MaterialTheme.typography.bodyMedium)
                if (mine) {
                    Text(
                        stringResource(R.string.delete),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp).clickable(onClick = onDelete),
                    )
                }
            }
        }
    }
}
