package com.fantasyfools.ironsrpgbridge.client;

import io.redspace.ironsspellbooks.player.ClientMagicData;

/**
 * Isolated client-only accessor for synced Iron's Spells Mana so common mixins
 * never load client-only classes on a dedicated server.
 */
public final class ClientManaAccess {

    private ClientManaAccess() {
    }

    public static float getPlayerMana() {
        return ClientMagicData.getPlayerMana();
    }
}
