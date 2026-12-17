package com.dielruim.ours;

import androidx.core.content.FileProvider;

/** Свой наследник, чтобы не конфликтовать с другими FileProvider в приложении. */
public class WishFileProvider extends FileProvider {}
