package com.learnmagic.town;

/**
 * Contents of the Book of Knowledge pedestal in the Hearthglen library.
 * Reading a chapter records it in the run state (journal "Knowledge" section);
 * the chapters are plain lore entries today and can later be wired to sigil
 * recipes / lessons without changing the overlay or the save format.
 */
public final class LibraryBook {
    public static final class Chapter {
        public final String id;
        public final String titleKey;
        public final String bodyKey;

        Chapter(String id, String titleKey, String bodyKey) {
            this.id = id;
            this.titleKey = titleKey;
            this.bodyKey = bodyKey;
        }
    }

    private static final Chapter[] CHAPTERS = {
            new Chapter("elements", "book.elements.title", "book.elements.body"),
            new Chapter("orbs", "book.orbs.title", "book.orbs.body"),
            new Chapter("sigils", "book.sigils.title", "book.sigils.body"),
            new Chapter("hearthglen", "book.hearthglen.title", "book.hearthglen.body"),
            new Chapter("dark", "book.dark.title", "book.dark.body")
    };

    private LibraryBook() {
    }

    public static Chapter[] chapters() {
        return CHAPTERS;
    }
}
