package org.atypical.carabassa.core.model;

/** What a user can be allowed to do. The security module gives the permissions, and whoever needs one asks for it. */
public final class Permission {

    /** To create, change and delete data. Reading needs none. */
    public static final String WRITE = "WRITE";

    private Permission() {
    }

}
