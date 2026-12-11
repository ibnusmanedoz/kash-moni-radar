package com.kashmoni.radar.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class UsersTest {

    @Test
    fun registerFindByTokenAndReload() {
        val dir = Files.createTempDirectory("radar-users").toFile()
        val users = Users(dir)
        val (u, token) = users.create(1_000)
        assertEquals(u.id, users.byToken(token)?.id)
        assertNull(users.byToken(token + "x"))
        assertNotEquals(token, u.tokenHash)          // the token itself is never stored
        assertEquals(u.id, users.byLinkCode(u.linkCode)?.id)

        users.update(u.id) { it.copy(telegramChatId = 42, pro = true) }
        val again = Users(dir)                       // survives a restart
        assertEquals(42L, again.get(u.id)?.telegramChatId)
        assertTrue(again.get(u.id)!!.pro)
    }
}
