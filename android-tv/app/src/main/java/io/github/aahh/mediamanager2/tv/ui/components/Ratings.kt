// tv/Watch/Ratings — https://www.figma.com/design/LOntH5HQXfvTnfapJoyoqZ/?node-id=162-16877 (drawn 20 high, as T05 · Discover node-id=175-45792)
package io.github.aahh.mediamanager2.tv.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.aahh.mediamanager2.tv.R
import io.github.aahh.mediamanager2.tv.ui.AppTheme
import io.github.aahh.mediamanager2.tv.ui.Tokens

/** The rating sites a title's top shows; Rotten Tomatoes is two, its fresh and rotten logos. */
enum class RatingSite { Imdb, RottenFresh, RottenRotten, Metacritic }

/** One site's score, already written as it is shown ("8.1", "94%", "79"). */
data class Score(val site: RatingSite, val text: String)

/**
 * One 20-high row of rating sites, each its own logo, 6, then its score in Barlow 600 16/20; 16 between sites. A site is
 * only ever its logo, never its name. An empty list draws nothing.
 */
@Composable
fun Ratings(scores: List<Score>, modifier: Modifier = Modifier) {
    if (scores.isEmpty()) return
    Row(modifier.height(20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        scores.forEach { score ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (score.site) {
                    RatingSite.Imdb -> Image(painterResource(R.drawable.logo_imdb), "IMDb", Modifier.size(25.dp, 10.dp))
                    RatingSite.RottenFresh ->
                        Image(painterResource(R.drawable.logo_rotten_tomatoes_fresh), "Rotten Tomatoes", Modifier.size(20.dp))
                    RatingSite.RottenRotten ->
                        Image(painterResource(R.drawable.logo_rotten_tomatoes_rotten), "Rotten Tomatoes", Modifier.size(20.dp))
                    RatingSite.Metacritic -> Image(painterResource(R.drawable.logo_metacritic), "Metacritic", Modifier.size(20.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(score.text, style = TvText.number(16).copy(lineHeight = 20.sp), color = Tokens.foreground, maxLines = 1)
            }
        }
    }
}

@Preview(widthDp = 360, heightDp = 80, backgroundColor = 0xFF0C0F14, showBackground = true)
@Composable
private fun RatingsPreview() = AppTheme {
    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Ratings(listOf(Score(RatingSite.Imdb, "8.1"), Score(RatingSite.RottenFresh, "94%"), Score(RatingSite.Metacritic, "79")))
        Ratings(listOf(Score(RatingSite.Imdb, "5.4"), Score(RatingSite.RottenRotten, "41%")))
    }
}
