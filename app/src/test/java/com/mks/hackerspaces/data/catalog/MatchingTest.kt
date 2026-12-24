package com.mks.hackerspaces.data.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private fun s(name: String, web: String?, position: Coordinates?) =
    Candidate("s:$name", name, listOfNotNull(web), position)

private fun l(name: String, position: Coordinates?, vararg webs: String) =
    Candidate("l:$name", name, webs.toList(), position)

/** Real entries of both sources, as published on 2026-12-24. */
class MatchingTest {
    private val spaces = listOf(
        s("MakeSpace Madrid", "https://makespacemadrid.org", Coordinates(40.46171, -3.70434)),
        s("FabLab Allgäu", "https://fablab-allgaeu.de", Coordinates(47.72952, 10.31253)),
        s("FabLab Lübeck e.V.", "https://fablab-luebeck.de/", Coordinates(53.83384, 10.69385)),
        s("FAU FabLab", "https://fablab.fau.de/", Coordinates(49.574, 11.03)),
        s("FabLab Nürnberg", "http://fablab-nuernberg.de/", Coordinates(49.43765, 10.99254)),
        s("Créalab - FabLab B3", "https://b3.provincedeliege.be/exploratoiredespossibles/fablab", Coordinates(50.64387, 5.58976)),
        s("Hackerspace Kraków", "https://hackerspace-krk.pl/", Coordinates(50.0443, 19.95631)),
        s("FabLab Karlsruhe e.V.", "https://fablab-karlsruhe.de/", Coordinates(49.00445, 8.42918)),
        s("Munich Maker Lab", "https://munichmakerlab.de/", Coordinates(48.15875, 11.54823)),
        s("/dev/tal", "https://www.devtal.de/blog/", Coordinates(51.26695, 7.1457)),
        s("MakerSpace Bonn e.V.", "https://www.makerspacebonn.de", Coordinates(50.69817, 7.14513)),
        s("Pangloss Labs #1", "https://panglosslabs.org", Coordinates(46.25947, 6.10773)),
        s("FabLab Chemnitz", "https://stadtfabrikanten.org", Coordinates(50.83194, 12.94056)),
        s("Chaos Computer Club Chemnitz", "https://chaoschemnitz.de", Coordinates(50.83066, 12.93954)),
        s("dezentrale", "https://dezentrale.space", Coordinates(51.3464, 12.39622)),
        s("Maker Space", "https://www.makerspace.org.uk/", Coordinates(54.9652, -1.60233)),
        s("IT-Syndikat", "https://it-syndikat.org/", Coordinates(47.25783, 11.3961)),
        s("Pixelbar", "https://pixelbar.nl", Coordinates(51.90308, 4.44964)),
        s("sandb0x", "https://t.me/sandbox_space", Coordinates(41.72921, 44.7544)),
    )
    private val labs = listOf(
        l("Makespace Madrid", Coordinates(40.46172, -3.70436), "http://makespacemadrid.org", "https://twitter.com/@MakeSpaceMadrid", "http://www.flickr.com/photos/makespacemadrid", "https://www.facebook.com/pages/Makespace-Madrid/477334925648477", "http://www.meetup.com/Makespace-Madrid/", "http://wiki.makespacemadrid.org"),
        l("FabLab Allgäu", Coordinates(47.71, 10.32044), "http://www.fablab-allgaeu.de"),
        l("FabLab-Lübeck", Coordinates(53.83488, 10.69745), "http://www.fablab-luebeck.de", "http://forum.fablab-luebeck.de"),
        l("FAU FabLab", Coordinates(49.57421, 11.02986), "https://www.facebook.com/FAUFabLab", "https://twitter.com/FAUFabLab", "https://fablab.fau.de"),
        l("Fab Lab Region Nürnberg e.V.", Coordinates(49.43764, 10.99247), "http://www.fablab-nuernberg.de", "http://www.fb.com/FabLabNuernberg", "http://wiki.fablab-nuernberg.de"),
        l("FabLab B3", Coordinates(50.64487, 5.59055), "https://b3.provincedeliege.be/exploratoiredespossibles/fablab"),
        l("Hackerspace Kraków", Coordinates(50.0443, 19.95708), "http://hackerspace-krk.pl", "https://www.facebook.com/HackerspaceKrakow/", "http://www.meetup.com/hackerspacekrakow", "https://social.hackerspace.pl/@hskrk"),
        l("FabLab Karlsruhe e.V", Coordinates(49.00455, 8.42915), "https://fablab-karlsruhe.de"),
        l("Munich Maker Lab", Coordinates(48.15875, 11.55042), "https://munichmakerlab.de", "https://twitter.com/munichmakerlab", "https://www.instagram.com/munichmakerlab/"),
        l("/dev/tal e.V.", Coordinates(51.26659, 7.145), "http://www.devtal.de", "http://www.devtal.de/wiki/RepRap", "http://www.devtal.de/wiki/Fablab/Ausstattung/GCC_Spirit_40W", "http://www.devtal.de/blog/2014/06/12/lasercutter/", "http://www.devtal.de/blog/2012/11/21/mendelmax-how-to-print-with-success/"),
        l("MakerSpace Bonn", Coordinates(50.69804, 7.14502), "https://makerspacebonn.de/"),
        l("Pangloss Labs Fablab", Coordinates(46.25186, 6.113), "http://panglosslabs.org", "http://facebook.com/panglosslabs"),
        l("FabLab Chemnitz", Coordinates(50.8313, 12.93991), "https://stadtfabrikanten.org", "https://gitea.fablabchemnitz.de"),
        l("DEZENTRALE", Coordinates(51.51007, 7.43978)),
        l("makerspace", Coordinates(46.49828, 11.35479), "http://makerspace.inf.unibz.it/"),
        l("Spielraum FabLab", Coordinates(47.25867, 11.39554), "http://fablab.spielraumfueralle.at/"),
        l("HET LAB Rotterdam", Coordinates(51.90304, 4.44955), "http://www.hetlabrotterdam.nl"),
        l("UnternehmerTUM MakerSpace", Coordinates(48.15649, 11.55172), "http://maker-space.de"),
        l("Utopiawerkstadt", Coordinates(51.26687, 7.14539), "http://devtal.de", "http://twitter.com/devtal"),
        l("Tinki Lab", Coordinates(-11.88539, -77.02596), "https://www.instagram.com/tinkilab", "https://www.tiktok.com/@tinkilab", "https://www.facebook.com/tinkilab", "https://t.me/tinkilab", "https://tinkilab.com", "https://chat.whatsapp.com/IkdynvPYhMf5bDMLgMLjdc", "https://www.youtube.com/@tinkilab"),
        l("FabLab Lüneburg", Coordinates(53.23118, 10.40441), "https://www.fablab-lueneburg.org", "https://t.me/joinchat/AAAAAEFsdfrBywWmSt1rmA", "https://www.facebook.com/fablablueneburg/", "https://twitter.com/FabLabLG", "https://www.youtube.com/channel/UCCqdcJrIRzQ19tkU4qcrNSA", "https://www.instagram.com/fablablg/"),
    )

    private fun match(vararg spaces: Candidate, labs: List<Candidate> = this.labs) =
        matchLabs(spaces.toList(), labs).map { it.key.removePrefix("s:") to it.value.removePrefix("l:") }.toMap()

    @Test
    fun `the real duplicates are joined and nothing else`() {
        assertEquals(
            mapOf(
                "MakeSpace Madrid" to "Makespace Madrid",
                "FabLab Allgäu" to "FabLab Allgäu",
                "FabLab Lübeck e.V." to "FabLab-Lübeck",
                "FAU FabLab" to "FAU FabLab",
                "FabLab Nürnberg" to "Fab Lab Region Nürnberg e.V.",
                "Créalab - FabLab B3" to "FabLab B3",
                "Hackerspace Kraków" to "Hackerspace Kraków",
                "FabLab Karlsruhe e.V." to "FabLab Karlsruhe e.V",
                "Munich Maker Lab" to "Munich Maker Lab",
                "/dev/tal" to "/dev/tal e.V.",
                "MakerSpace Bonn e.V." to "MakerSpace Bonn",
                "Pangloss Labs #1" to "Pangloss Labs Fablab",
                "FabLab Chemnitz" to "FabLab Chemnitz",
            ),
            matchLabs(spaces, labs).map { it.key.removePrefix("s:") to it.value.removePrefix("l:") }.toMap(),
        )
    }

    private fun only(space: String, lab: String) =
        match(spaces.single { it.name == space }, labs = labs.filter { it.name == lab })

    @Test
    fun `being close is not enough`() {
        assertTrue(only("Chaos Computer Club Chemnitz", "FabLab Chemnitz").isEmpty())
        assertTrue(only("IT-Syndikat", "Spielraum FabLab").isEmpty())
        assertTrue(only("Pixelbar", "HET LAB Rotterdam").isEmpty())
        assertTrue(only("Munich Maker Lab", "UnternehmerTUM MakerSpace").isEmpty())
    }

    @Test
    fun `the same name far away is another place`() {
        assertTrue(only("dezentrale", "DEZENTRALE").isEmpty())
        assertTrue(only("Maker Space", "makerspace").isEmpty())
    }

    @Test
    fun `a host shared by many says nothing`() {
        val sandbox = spaces.single { it.name == "sandb0x" }
        assertTrue(match(sandbox).isEmpty())
        // Not even next door: on a platform the path is the site
        val neighbour = l("Other", sandbox.position, "https://t.me/other")
        assertTrue(match(sandbox, labs = listOf(neighbour)).isEmpty())
    }

    @Test
    fun `a lab joins one space and a space one lab`() {
        val devtal = spaces.single { it.name == "/dev/tal" }
        // The doubtful neighbour with the same website loses to the one with the same name too
        assertEquals(mapOf("/dev/tal" to "/dev/tal e.V."), match(devtal))
        val twin = devtal.copy(id = "s:twin", name = "twin")
        assertEquals(1, matchLabs(listOf(devtal, twin), labs.filter { it.name == "/dev/tal e.V." }).size)
    }

    @Test
    fun `without a position both the name and the website are needed`() {
        val space = s("Lab", "https://lab.example", Coordinates(1.0, 1.0))
        assertEquals(mapOf("Lab" to "Lab e.V."), match(space, labs = listOf(l("Lab e.V.", null, "http://www.lab.example/"))))
        assertTrue(match(space, labs = listOf(l("Other", null, "https://lab.example"))).isEmpty())
        assertTrue(match(space, labs = listOf(l("Lab", null))).isEmpty())
    }

    @Test
    fun `two sections of one website can be two places`() {
        val club = s("Club", "https://uni.example/club", Coordinates(1.0, 1.0))
        assertTrue(match(club, labs = listOf(l("Workshop", Coordinates(1.0, 1.0), "https://uni.example/workshop"))).isEmpty())
    }

    @Test
    fun `a generic name alone does not identify a place`() {
        val space = s("FabLab", null, Coordinates(1.0, 1.0))
        assertTrue(match(space, labs = listOf(l("Fab Lab", Coordinates(1.0, 1.0)))).isEmpty())
    }
}
