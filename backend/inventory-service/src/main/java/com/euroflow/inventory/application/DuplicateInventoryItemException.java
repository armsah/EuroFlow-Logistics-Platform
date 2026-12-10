package com.euroflow.inventory.application;

public class DuplicateInventoryItemException
        extends RuntimeException {

    public DuplicateInventoryItemException(String sku) {

        super("Inventory item already exists: " + sku);
    }
}
