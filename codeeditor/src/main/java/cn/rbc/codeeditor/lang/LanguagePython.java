/*
 * Copyright (c) 2011 Tah Wei Hoon.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Apache License Version 2.0,
 * with full text available at http://www.apache.org/licenses/LICENSE-2.0.html
 *
 * This software is provided "as is". Use at your own risk.
 */
package cn.rbc.codeeditor.lang;
import cn.rbc.codeeditor.util.*;
import cn.rbc.codeeditor.lang.c.*;
import java.util.*;

/**
 * Singleton class containing the symbols and operators of the Python language
 */
public class LanguagePython extends Language{
	private static Language _theOne = null;
	
	private final static String[] keywords = {
		"and", "assert", "async", "await", "break", "case", "class", "continue", "def", "del",
		"elif", "else", "except", "finally", "for", "from",
		"global", "if", "import", "in", "is", "lambda", "match", "nonlocal", "not", "or",
		"pass", "raise", "return", "try", "while", "with",
		"yield"
		};
	private final static String[] keynames = {"True","False","None"};
    private final static char[] operators = {
		'(', ')', '{', '}', '.', ',', ';', '=', '+', '-',
		'/', '*', '&', '!', '|', ':', '[', ']', '<', '>',
		'~', '%', '^'
	}; // no ternary operator ? :

	public static Language getInstance(){
		if(_theOne == null){
			_theOne = new LanguagePython();
		}
		return _theOne;
	}

    @Override
    public boolean isProgLang()
    {
        return true;
    }

    
	private LanguagePython(){
		setKeywords(keywords);
		setOperators(operators);
        addKeynames(keynames);
	}

    private Lexer lx;
    @Override
    public Lexer newLexer(CharSeqReader reader) {
        if (lx==null) {
            CppLexer cx = new CppLexer(reader);
            lx = cx;
            int l = keywords.length;
            Set<String> keys = new HashSet<>();
            for (int i=0;i<l;i++) {
                keys.add(keywords[i]);
            }
            for (int i=0;i<keynames.length;i++) {
                keys.add(keynames[i]);
            }
            cx.keywords = keys;
            cx.types = Collections.emptySet();
            cx.trackPreprocessor = false;
            cx.triquoteString = true;
            cx.comment = CppLexer.COMMENT_X;
        } else lx.yyreset(reader);
        return lx;
	}
}
