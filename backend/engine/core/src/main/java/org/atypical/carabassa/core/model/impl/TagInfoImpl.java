package org.atypical.carabassa.core.model.impl;

import org.atypical.carabassa.core.model.TagInfo;
import org.atypical.carabassa.core.model.enums.ValueType;

public class TagInfoImpl implements TagInfo {

    private Long id;
    private String tagName;
    private String description;
    private String alias;
    private Boolean internal;
    private Boolean sortable;
    private ValueType type;
    private Boolean showInHelp;

    @Override
    public Long getId() {
        return id;
    }

    @Override
    public void setId(Long id) {
        this.id = id;
    }

    @Override
    public String getTagName() {
        return tagName;
    }

    @Override
    public void setTagName(String tagName) {
        this.tagName = tagName;
    }

    @Override
    public String getDescription() {
        return description;
    }

    @Override
    public void setDescription(String description) {
        this.description = description;
    }

    @Override
    public String getAlias() {
        return alias;
    }

    @Override
    public void setAlias(String alias) {
        this.alias = alias;
    }

    @Override
    public Boolean getInternal() {
        return internal;
    }

    @Override
    public void setInternal(Boolean internal) {
        this.internal = internal;
    }

    @Override
    public Boolean getSortable() {
        return sortable;
    }

    @Override
    public void setSortable(Boolean sortable) {
        this.sortable = sortable;
    }

    @Override
    public ValueType getType() {
        return type;
    }

    @Override
    public void setType(ValueType type) {
        this.type = type;
    }

    @Override
    public Boolean getShowInHelp() {
        return showInHelp;
    }

    @Override
    public void setShowInHelp(Boolean showInHelp) {
        this.showInHelp = showInHelp;
    }

}
