package com.nexusstream.app;

/** Um canal da playlist M3U. */
final class Channel {
    final String name, url, logo, group, lower;

    Channel(String name, String url, String logo, String group) {
        this.name = name;
        this.url = url;
        this.logo = logo;
        this.group = group;
        this.lower = name.toLowerCase();  // pesquisa sem refazer toLowerCase a cada letra
    }
}
