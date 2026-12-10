package com.euroflow.inventory.infrastructure.security;

public final class InventoryAuthorities {

    public static final String READ = "Inventory.Read";
    public static final String WRITE = "Inventory.Write";
    public static final String ADMIN = "Inventory.Admin";

    public static final String ROLE_READ = "ROLE_" + READ;
    public static final String ROLE_WRITE = "ROLE_" + WRITE;
    public static final String ROLE_ADMIN = "ROLE_" + ADMIN;

    public static final String SCOPE_READ =
            "SCOPE_Inventory.Read.Delegated";

    public static final String SCOPE_WRITE =
            "SCOPE_Inventory.Write.Delegated";

    private InventoryAuthorities() {
    }
}
