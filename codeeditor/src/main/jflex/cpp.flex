package cn.rbc.codeeditor.lang.c;

import cn.rbc.codeeditor.util.Lexer;

%%

%public
%class CppLexer
%implements Lexer

%unicode

%line
%column
%char
%type int

%{
public boolean trackPreprocessor = true;
public boolean backquoteString;
public boolean triquoteString;
public final static int COMMENT_NONE=0,COMMENT_C=1,COMMENT_X=2,COMMENT_N=3;
public int comment;
private int lastState;
private String rquote;
public java.util.Set<String> keywords, types;
private int preprocess(int state) {
if (trackPreprocessor) {yybegin(state);return PRETREATMENT_LINE; } if (comment==COMMENT_X) {lastState=YYINITIAL;yybegin(COM);return COMMENT;} yypushback(yylength()-1);return ERROR;
}
%}

/* main character classes */
WhiteCharacter = [ \t\f]

/* 注释 *
Comment = {TraditionalComment} | {EndOfLineComment}
TraditionalComment = "/*"([^*] | \*+[^*/])*(\*+"/")?
EndOfLineComment = "//" (.|\\\R)*
*/
/* 标识符 */
Identifier = [:jletter:][:jletterdigit:]*

/* 整数 */
DecIntegerLiteral = {DecDigit} [uU]?
DecLongLiteral    = {DecDigit} ([lL]|[lL][uU]|[uU][lL])
DecDigit          = (0 | [1-9][0-9]*)

HexIntegerLiteral = 0 [xX] 0* {HexDigit} {1,8} [uU]?
HexLongLiteral    = 0 [xX] 0* {HexDigit} {1,16} ([lL]|[lL][uU]|[uU][lL])
HexDigit          = [0-9a-fA-F]

OctIntegerLiteral = 0+ [1-3]? {OctDigit} {1,15} [uU]?
OctLongLiteral    = 0+ 1? {OctDigit} {1,21} ([lL]|[lL][uU]|[uU][lL])
OctDigit          = [0-7]
    
/* 浮点数 */        
FloatLiteral  = ({FLit1}|{FLit2}|{FLit3}) {Exponent}? [fF]
DoubleLiteral = ({FLit1}|{FLit2}|{FLit3}) {Exponent}?

FLit1    = [0-9]+ \. [0-9]* 
FLit2    = \. [0-9]+ 
FLit3    = [0-9]+ 
Exponent = [eEpP] [+-]? [0-9]+

/* 字符串和字符 */
StringCharacter = [^\r\n\"\\]
SingleCharacter = [^\r\n\'\\]
DCharSeq = [^\s\(\)\\\t\f\v\R]*

/*预处理*/
Preprocess = #{WhiteCharacter}*(define|error|else|elif|endif|if|ifdef|ifndef|line|pragma|undef|warning)
IncludeLine = #{WhiteCharacter}*include

Escape = \\

%state STRING,CHARLITERAL,PRETREATMENT,INCLUDE,RAW_STRING,BQ_STRING,TQ_STRING,COM,MULTICOM

%%

<YYINITIAL> {

  /*Include*/
  {IncludeLine}			 { return preprocess(INCLUDE);}
  
   /*预处理*/
  {Preprocess}			 { return preprocess(PRETREATMENT);}
  
  /* 分隔符 */
  "("                            { return LPAREN; }
  ")"                            { return RPAREN; }
  "{"                            { return LBRACE; }
  "}"                            { return RBRACE; }
  "["                            { return LBRACK; }
  "]"                            { return RBRACK; }
  ";"                            { return SEMICOLON; }
  ","                            { return COMMA; }
  "."                            { return DOT; }
  
  /* 运算符 */
  "="                            { return OPERATOR; }
  ">"                            { return OPERATOR; }
  "<"                            { return OPERATOR; }
  "!"                            { return OPERATOR; }
  "~"                            { return OPERATOR; }
  "?"                            { return OPERATOR; }
  ":"                            { return OPERATOR; }
  "+"                            { return OPERATOR; }
  "-"                            { return OPERATOR; }
  "*"                            { return OPERATOR; }
  "/"                            { return OPERATOR; }
  "&"                            { return OPERATOR; }
  "|"                            { return OPERATOR; }
  "^"                            { return OPERATOR; }
  "%"                            { return OPERATOR; }
  
  /* 字符串开始 */
  (u8|u|U|L)?\"                  { yybegin(STRING); return STRING_LITERAL;}

  /* 字符 */
  (u8|u|U|L)?\'                  { yybegin(CHARLITERAL);return CHARACTER_LITERAL; }

  /* 原始字符串 */
  R\"{DCharSeq}\(                { rquote=new String(zzBuffer,zzStartRead+2,zzMarkedPos-zzStartRead-3);yybegin(RAW_STRING);return STRING_LITERAL; }

  /* 反括号字符串 */
  `                              { if (backquoteString) {yybegin(BQ_STRING); return STRING_LITERAL;} return ERROR;}

  /* 三括号字符串 */
  \"\"\" | \'\'\'                { char c=zzBuffer[zzStartRead]; if (triquoteString) {lastState=c;yybegin(TQ_STRING); return STRING_LITERAL;}return c=='"'?STRING_LITERAL:CHARACTER_LITERAL;}
  /* numeric literals */

  /* This is matched together with the minus, because the number is too big to 
     be represented by a positive integer. */
  
  {DecIntegerLiteral}            { return INTEGER_LITERAL; }
  {DecLongLiteral}               { return INTEGER_LITERAL; }
  
  {HexIntegerLiteral}            { return INTEGER_LITERAL; }
  {HexLongLiteral}               { return INTEGER_LITERAL; }
 
  {OctIntegerLiteral}            { return INTEGER_LITERAL; }  
  {OctLongLiteral}               { return INTEGER_LITERAL; }
  
  {FloatLiteral}                 { return FLOATING_POINT_LITERAL; }
  {DoubleLiteral}                { return FLOATING_POINT_LITERAL; }
  {DoubleLiteral}[dD]            { return FLOATING_POINT_LITERAL; }
  
  /* comments */
  /*{Comment}                      { return COMMENT; }*/
  "//"                 { if((comment&COMMENT_C)!=0){lastState=YYINITIAL;yybegin(COM);return COMMENT;}return OPERATOR;}
  "#"                  { if(comment==COMMENT_X){lastState=YYINITIAL;yybegin(COM);return COMMENT;}return ERROR;}
  "/*"                 { if((comment&COMMENT_C)!=0){lastState=YYINITIAL;yybegin(MULTICOM);return COMMENT;}return OPERATOR;}

  /* 换行符 */
  \R                   { return NEW_LINE; }

    /* 空白符 */
  \s                  { return WHITE_SPACE; }
  
  /* 标识符 */ 
  {Identifier}                   { String idt = yytext(); if (keywords.contains(idt)) return KEYWORD; else if (types.contains(idt)) return TYPE; else return IDENTIFIER; } 
  
}
/*include*/
<INCLUDE>{
	[a-zA-Z0-9_-]			{ return PRETREATMENT_LINE; }
	\" .* \"             { return STRING_LITERAL; }
    "<" .* ">"            { return STRING_LITERAL; }
   // ">"             { return PRETREATMENT_LINE; }
    "."             { return PRETREATMENT_LINE; }
	/*{Comment}		{ return COMMENT; }*/
	"//"            { lastState=INCLUDE;yybegin(COM);return COMMENT;}
	"/*"            { lastState=INCLUDE;yybegin(MULTICOM);return COMMENT;}
	\R				{ yybegin(YYINITIAL);return NEW_LINE; }
	\s				{ return PRETREATMENT_LINE; }
	"/"             { return PRETREATMENT_LINE; }
}
/*其他预处理*/
<PRETREATMENT>{
  .				{ return PRETREATMENT_LINE; }
  {Escape}\R    { return PRETREATMENT_LINE; }
  \R							{ yybegin(YYINITIAL);return NEW_LINE; }
  /*{Comment}						{ return COMMENT; }
  "//"            { lastState=PRETREATMENT;yybegin(COM);return COMMENT;}*/
	"/*"            { lastState=PRETREATMENT;yybegin(MULTICOM);return COMMENT;}
}

<STRING> {
  \"                             { yybegin(YYINITIAL);return STRING_LITERAL;}
  {StringCharacter}+             	{  return STRING_LITERAL;}
  {Escape}\s*\R				{ return STRING_LITERAL;}
  \\.				            { return STRING_LITERAL;}
  \R		             	    {yybegin(YYINITIAL);return NEW_LINE;}
}

<CHARLITERAL> {
   \'							{yybegin(YYINITIAL);return CHARACTER_LITERAL;}
  {SingleCharacter}          	{  return CHARACTER_LITERAL; }
  {Escape}\s*\R				{ return CHARACTER_LITERAL;}
   \\.				            { return CHARACTER_LITERAL;}
  \R               {yybegin(YYINITIAL);return NEW_LINE;}
}

<RAW_STRING> {
  \){DCharSeq}\"   {if(new String(zzBuffer,zzStartRead+1,zzMarkedPos-zzStartRead-2).equals(rquote))yybegin(YYINITIAL); return STRING_LITERAL;}
  [^\)]+|\)         {return STRING_LITERAL;}
}

<TQ_STRING> {
  \"\"\"|\'\'\'   {if(lastState==zzBuffer[zzStartRead])yybegin(YYINITIAL);return STRING_LITERAL;}
  [^\'\"]+       {return STRING_LITERAL;}
  . {return STRING_LITERAL;}
}

<BQ_STRING> {
  {Escape}`       { return STRING_LITERAL; }
  `               { yybegin(YYINITIAL);return STRING_LITERAL; }
  [^`]            { return STRING_LITERAL; }
}

<COM> {
    \R            {yybegin(lastState);return NEW_LINE; }
    .             {return COMMENT;}
    {Escape}\s*\R  {if(comment!=COMMENT_N)yybegin(lastState);return COMMENT;}
}
<MULTICOM> {
    "*/"          {yybegin(lastState);return COMMENT;}
    .           {return COMMENT;}
    \R           {return COMMENT;}
}
/* error fallback */
[^]                              { return ERROR; }
<<EOF>>                          { rquote=null;return EOF; }
