package com.euroflow.order.infrastructure.security;

public final class OrderAuthorities {

    public static final String READ = "Orders.Read";
    public static final String WRITE = "Orders.Write";
    public static final String ADMIN = "Orders.Admin";

    public static final String ROLE_READ = "ROLE_" + READ;
    public static final String ROLE_WRITE = "ROLE_" + WRITE;
    public static final String ROLE_ADMIN = "ROLE_" + ADMIN;

    public static final String SCOPE_READ =
            "SCOPE_Orders.Read.Delegated";

    public static final String SCOPE_WRITE =
            "SCOPE_Orders.Write.Delegated";

    private OrderAuthorities() {
    }
}
