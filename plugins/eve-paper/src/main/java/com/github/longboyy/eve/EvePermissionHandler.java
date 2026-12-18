package com.github.longboyy.eve;

import net.dv8tion.jda.api.entities.User;
import vg.civcraft.mc.namelayer.GroupManager;
import vg.civcraft.mc.namelayer.permission.PermissionType;
import java.util.Arrays;
import java.util.List;

public class EvePermissionHandler {

    private static PermissionType createRelay;
    private static PermissionType listRelays;
    private static PermissionType deleteRelay;

    private EvePermissionHandler(){}

    public static void setup(){
        List<GroupManager.PlayerType> adminsAndAbove = Arrays.asList(GroupManager.PlayerType.ADMINS, GroupManager.PlayerType.OWNER);
        List<GroupManager.PlayerType> modsAndAbove = Arrays.asList(GroupManager.PlayerType.MODS, GroupManager.PlayerType.ADMINS, GroupManager.PlayerType.OWNER);
        createRelay = PermissionType.registerPermission("CREATE_EVE_RELAY", adminsAndAbove, "Allows creating Discord relays for this group");
        listRelays = PermissionType.registerPermission("LIST_EVE_RELAYS", modsAndAbove, "Allows listing this group's Discord relays in-game");
        deleteRelay = PermissionType.registerPermission("DELETE_EVE_RELAY", adminsAndAbove, "Allows deleting this group's Discord relays in-game");
    }

    public static PermissionType getCreateRelayPermission(){
        return createRelay;
    }

    public static PermissionType getListRelaysPermission(){
        return listRelays;
    }

    public static PermissionType getDeleteRelayPermission(){
        return deleteRelay;
    }

}
