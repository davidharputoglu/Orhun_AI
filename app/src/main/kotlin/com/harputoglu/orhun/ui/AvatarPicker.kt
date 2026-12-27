package com.harputoglu.orhun.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harputoglu.orhun.util.AvatarCatalog

/**
 * Galerie des avatars intégrés (têtes de robot et mini-personnages).
 * Utilisée dans les paramètres du robot et dans la création/édition d'un profil.
 */
@Composable
fun AvatarPicker(
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    avatarSize: Int = 64
) {
    val selected = AvatarCatalog.normalize(selectedId)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AvatarCatalog.ids.chunked(4).forEach { rowIds ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowIds.forEach { id ->
                    val isSelected = id == selected
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onSelect(id) }
                            .padding(vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(avatarSize.dp)
                                .clip(CircleShape)
                                .then(
                                    if (isSelected) {
                                        Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(if (isSelected) 3.dp else 0.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            AvatarImage(
                                avatarId = id,
                                contentDescription = stringResource(AvatarCatalog.labelFor(id)),
                                modifier = Modifier
                                    .size(avatarSize.dp)
                                    .clip(CircleShape)
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(AvatarCatalog.labelFor(id)),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                repeat(4 - rowIds.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

/** Affiche un avatar intégré (image) ou l'anneau de runes animé. */
@Composable
fun AvatarImage(
    avatarId: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    val id = AvatarCatalog.normalize(avatarId)
    val desc = contentDescription ?: stringResource(AvatarCatalog.labelFor(id))
    if (id == AvatarCatalog.RUNES_ID) {
        RuneRing(modifier = modifier, contentDescription = desc)
    } else {
        Image(
            painter = painterResource(AvatarCatalog.drawableFor(id)),
            contentDescription = desc,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    }
}
