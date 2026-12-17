package com.example.logistics.common.ui;

public record BreadcrumbItem(String label, String url, boolean current) {
    public static BreadcrumbItem link(String label, String url) {
        return new BreadcrumbItem(label, url, false);
    }

    public static BreadcrumbItem current(String label) {
        return new BreadcrumbItem(label, null, true);
    }
}
