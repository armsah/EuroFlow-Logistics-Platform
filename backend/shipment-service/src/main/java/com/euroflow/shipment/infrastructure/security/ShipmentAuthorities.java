package com.euroflow.shipment.infrastructure.security;

public final class ShipmentAuthorities {

    public static final String READ = "Shipments.Read";

    public static final String WRITE = "Shipments.Write";

    public static final String ADMIN = "Shipments.Admin";

    public static final String ROLE_READ = "ROLE_" + READ;

    public static final String ROLE_WRITE = "ROLE_" + WRITE;

    public static final String ROLE_ADMIN = "ROLE_" + ADMIN;

    public static final String SCOPE_READ =
            "SCOPE_Shipments.Read.Delegated";

    public static final String SCOPE_WRITE =
            "SCOPE_Shipments.Write.Delegated";

    private ShipmentAuthorities() {
    }
}
