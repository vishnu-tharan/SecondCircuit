package com.secondcircuit.model;

public enum DeviceCategory {
    MOBILE_PHONES("Mobile phones"),
    LAPTOPS_AND_TABLETS("Laptops and tablets"),
    DESKTOP_COMPUTERS("Desktop computers"),
    MONITORS("Monitors"),
    PRINTERS_AND_SCANNERS("Printers and scanners"),
    COMPUTER_ACCESSORIES("Computer accessories"),
    NETWORK_EQUIPMENT("Network equipment"),
    CHARGERS_AND_CABLES("Chargers and cables"),
    BATTERIES("Batteries"),
    OTHER_ELECTRONICS("Other electronics");

    private final String label;

    DeviceCategory(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
