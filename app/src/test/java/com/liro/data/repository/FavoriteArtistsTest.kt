package com.liro.data.repository

import com.liro.model.Artist
import com.liro.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class FavoriteArtistsTest {

    private fun song(id: String, artist: String, art: String? = "art-$id") = Song(id, id, artist, 200, "thumb-$id", artworkUrl = art)

    @Test
    fun `suma escuchas sin distinguir mayusculas y toma la imagen de su cancion mas escuchada`() {
        val frequent = listOf(
            song("a1", "Shakira") to 9,
            song("b1", "Soda Stereo", art = null) to 8,
            song("a2", "shakira") to 2,
            song("c1", "Karol G") to 4,
            song("d1", "Juanes") to 4,
        )
        assertEquals(
            listOf(
                Artist("Shakira", "art-a1", 11),
                Artist("Soda Stereo", "thumb-b1", 8),
                Artist("Karol G", "art-c1", 4), // a igualdad, el que aparece antes
            ),
            favoriteArtists(frequent, 3),
        )
    }
}
