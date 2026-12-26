package org.atypical.carabassa.core.component.util;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Locale;

@Component
public class LocalizedMessage {

    @Autowired
    private MessageSource messageSource;

    public String getText(String key) {
        Locale locale = LocaleContextHolder.getLocale();
        return messageSource.getMessage(key, null, locale);
    }

    public String getText(String key, Object... args) {
        Locale locale = LocaleContextHolder.getLocale();
        // as text, or an id over 999 would be written with separators
        Object[] texts = Arrays.stream(args).map(String::valueOf).toArray();
        return messageSource.getMessage(key, texts, locale);
    }
}
