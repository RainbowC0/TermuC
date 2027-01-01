package cn.rbc.termuc;
import android.content.*;
import android.net.*;
import android.os.*;
import android.util.*;
import cn.rbc.codeeditor.util.*;
import java.io.*;
import java.net.*;
import java.nio.charset.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;
import org.json.*;

import cn.rbc.codeeditor.util.Range;

public final class Lsp implements Runnable {
	final static int INITIALIZE = 0, INITIALIZED = 1,
	OPEN = 2, CLOSE = 3,
	COMPLETION = 4, FIX = 5, CHANGE = 6, SAVE = 7, NOTI = 8, SIGN_HELP = 9,
    FORMAT = 10, HIGHLIGHT = 11, CODEACTION = 12, EXECCMD = 13, SEMTOK = 14,
    SEMTOKD = 15, DEFIN = 16, RENAM = 17,
	ERROR = -1;
    static enum SemToken {
        NAMESPACE, TYPE, CLASS, ENUM, INTERFACE, STRUCT, TYPEPARAMETER, PARAMETER, VARIABLE, PROPERTY, ENUMMEMBER, EVENT, FUNCTION, METHOD, MACRO, KEYWORD, MODIFIER, COMMENT, STRING, NUMBER, REGEXP, OPERATOR, UNKNOWN
    };
	private final static String TAG = "LSP";
	private final static byte[] CONTENTLEN = "Content-Length: ".getBytes();
	private int tp;
	private Socket sk = new Socket();
	private Sender mSndr = new Sender();
	private char[] compTrigs = {}, sigTrigs = {};
    private SemToken[] semToks = {};
    private static final byte[] TERM = {};
	private Handler mRead;

	// In main thread
	public void start(Context mC, Handler read) {
		Utils.run(mC, "/system/bin/toybox", new String[]{"nc", "-l", "-s", Application.lsp_host, "-p", Integer.toString(Application.lsp_port), "-w", "6", "nice", "-n", "-20", "clangd", "--header-insertion-decorators=0"}, Utils.ROOT.getAbsolutePath(), true);
		mRead = read;
		new Thread(this).start();
        mSndr.clear();
	}

	public void end() {
		shutdown();
		exit();
        mSndr.offer(TERM);
	}

	public boolean isEnded() {
		return sk.isClosed() || !sk.isConnected();
	}

	public void run() {
		int i = 0;
		try{
			do {
				try {
					sk = new Socket(Application.lsp_host, Application.lsp_port);
				} catch (SocketException s) {
					Thread.sleep(250L);
				}
				i++;
			} while (i<=20 && isEnded());
			if (i>20)
				throw new IOException("Connection failed");
            new Thread(mSndr).start();
            BufferedInputStream br = new BufferedInputStream(sk.getInputStream());
            final int ctlen = CONTENTLEN.length;
            final byte[] lnbf = new byte[128];
            while (true) {
                int len = 0;
                while ((i = Utils.readLine(br, lnbf)) > 0) {
                    if (i > ctlen && Utils.arrNEquals(lnbf, CONTENTLEN, ctlen)) {
                        len = Integer.parseInt(new String(lnbf, ctlen, i - ctlen));
                    }
                }
                if (i < 0)
                    break;
                Message msg = new Message();
                msg.what = tp;
                byte[] strb = new byte[len];
                for (i = 0; i < len;) {
                    i += br.read(strb, i, len - i);
                }
                InputStream r = new ByteArrayInputStream(strb);
                JsonReader limitInput = new JsonReader(new InputStreamReader(r, StandardCharsets.UTF_8));
                msg.obj = limitInput;
                mRead.sendMessage(msg);
            }
		} catch (Exception ioe) {
			Log.e(TAG, ioe.getMessage());
		}
		mRead.sendEmptyMessage(ERROR);
	}

	protected static String wrap(String m, Object p, int id) {
		StringBuilder s = new StringBuilder("{\"jsonrpc\":\"2.0\"");
		if (id >= 0) {
			s.append(",\"id\":");s.append(id);
        }
		s.append(",\"method\":\"");s.append(m);
		s.append("\",\"params\":");s.append(JSONObject.wrap(p));
		s.append("}");
		return s.toString();
	}

	public void initialize(String root) {
		tp = INITIALIZE;
		StringBuilder sb = new StringBuilder("{\"processId\":");
		sb.append(android.os.Process.myPid());
		sb.append(",\"capabilities\":{\"workspace\":{\"applyEdit\":true,\"workspaceFolders\":true}}");
		if (root!=null) {
			sb.append(",\"rootUri\":");
			sb.append(JSONObject.quote(new File(root).toURI().toString()));
		}
		sb.append(",\"initializationOptions\":{\"fallbackFlags\":[\"-Wall\"]}}");
		mSndr.send("initialize", sb.toString(), 0);
	}

	public void setCompTrigs(char[] c) {
		compTrigs = c;
	}

	public byte isCompTrig(char c) {
		if (Character.isJavaIdentifierPart(c))
			return 1;
		for (int i=0,l=compTrigs.length; i<l; i++)
			if (compTrigs[i] == c)
				return 2;
		return 0;
	}

    public void setSigTrigs(char[] c) {
        sigTrigs = c;
    }

    public boolean isSigTrig(char c) {
        char[] sigs = sigTrigs;
        for (int i=0,l=sigs.length; i<l; i++)
            if (sigs[i] == c)
                return true;
        return false;
    }

    public void setSemToks(SemToken[] toks) {
        semToks = toks;
    }

    public int nativeToken(int semTok) {
        if (semTok >= semToks.length) return Tokenizer.UNKNOWN;
        switch (semToks[semTok]) {
            case NAMESPACE:
            case TYPE:
            case CLASS:
            case ENUM:
            case STRUCT:
            case INTERFACE: return Tokenizer.TYPE;
            case KEYWORD: return Tokenizer.KEYWORD;
        }
        return Tokenizer.UNKNOWN;
    }

    static SemToken semValueOf(String str) {
        try {
            return SemToken.valueOf(str);
        } catch (IllegalArgumentException ie) {
            return SemToken.UNKNOWN;
        }
    }

	public void initialized() {
		tp = INITIALIZED;
		mSndr.send("initialized", new HashMap<>(), -1);
	}

	public void didClose(File f) {
		HashMap<String,String> m = new HashMap<>();
		m.put("uri", Uri.fromFile(f).toString());
		HashMap<String,HashMap<String,String>> k = new HashMap<>();
		k.put("textDocument", m);
		tp = CLOSE;
		mSndr.send("textDocument/didClose", k, -1);
	}

	public void didOpen(File f, String lang, String ct) {
		StringBuilder m = new StringBuilder("{\"textDocument\":{\"uri\":");
		m.append(JSONObject.quote(Uri.fromFile(f).toString()));
		m.append(",\"languageId\":\"");m.append(lang);
		m.append("\",\"version\":0,\"text\":");
		m.append(JSONObject.quote(ct));
		m.append("}}");
		tp = OPEN;
		mSndr.send("textDocument/didOpen", m.toString(), -1);
	}

	public void didSave(File f) {
		StringBuilder s = new StringBuilder("{\"textDocument\":{\"uri\":");
		s.append(JSONObject.quote(Uri.fromFile(f).toString()));
		s.append("}}");
		tp = SAVE;
		mSndr.send("textDocument/didSave", s.toString(), -1);
	}

	public void didChange(File f, int version, String text) {
		StringBuilder sb = new StringBuilder("{\"textDocument\":{\"uri\":");
		sb.append(JSONObject.quote(Uri.fromFile(f).toString()));
		sb.append(",\"version\":");
		sb.append(version);
		sb.append("},\"contentChanges\":[{\"text\":");
		sb.append(JSONObject.quote(text));
		sb.append("}]}").toString();
		tp = CHANGE;
		mSndr.send("textDocument/didChange", sb.toString(), -1);
	}

	public void didChange(File f, int version, List<Range> chs) {
		StringBuilder sb = new StringBuilder("{\"textDocument\":{\"uri\":");
		sb.append(JSONObject.quote(Uri.fromFile(f).toString()));
		sb.append(",\"version\":");
		sb.append(version);
		sb.append("},\"contentChanges\":[");
		for (int i=0,j=chs.size(); i<j; i++) {
			Range c = chs.get(i);
			sb.append("{\"range\":{\"start\":{\"line\":");
			sb.append(c.stl);
			sb.append(",\"character\":");
			sb.append(c.stc);
			sb.append("},\"end\":{\"line\":");
			sb.append(c.enl);
			sb.append(",\"character\":");
			sb.append(c.enc);
			sb.append("}},\"text\":");
			sb.append(JSONObject.quote(c.msg));
			sb.append("},");
		}
		sb.setCharAt(sb.length()-1, ']');
		sb.append('}');
		tp = CHANGE;
		mSndr.send("textDocument/didChange", sb.toString(), -1);
	}

	public boolean completionTry(File f, int l, int c, char tgc) {
		byte b = isCompTrig(tgc);
		if (b==0)
			return false;
		StringBuilder sb = new StringBuilder("{\"textDocument\":{\"uri\":");
		sb.append(JSONObject.quote(Uri.fromFile(f).toString()));
		sb.append("},\"position\":{\"line\":");
		sb.append(l);
		sb.append(",\"character\":");
		sb.append(c);
		sb.append("},\"context\":{\"triggerKind\":");
		sb.append(b);
		if (b==2) {
			sb.append(",\"triggerCharacter\":\"");
			sb.append(tgc);
			sb.append('"');
		}
		sb.append("}}");
		tp = COMPLETION;
		//Log.d(TAG, sb.toString());
		mSndr.send("textDocument/completion", sb.toString(), COMPLETION);
		return true;
	}

    public boolean signatureHelpTry(File f, int l, int c, char tgc, boolean retrig) {
        if (!isSigTrig(tgc)) return false;
        StringBuilder sb = new StringBuilder("{\"textDocument\":{\"uri\":");
        sb.append(JSONObject.quote(Uri.fromFile(f).toString()));
        sb.append("},\"position\":{\"line\":");
        sb.append(l);
        sb.append(",\"character\":");
        sb.append(c);
        sb.append("},\"context\":{\"triggerKind\":2,\"triggerCharacter\":\"");
        sb.append(tgc);
        sb.append("\",\"isRetrigger\":");
        sb.append(retrig);
        sb.append("}}");
        tp = SIGN_HELP;
        mSndr.send("textDocument/signatureHelp", sb.toString(), SIGN_HELP);
        return true;
    }

	public void formatting(File fl, int tabSize, boolean useSpace) {
		StringBuilder sb = new StringBuilder("{\"textDocument\":{\"uri\":");
		sb.append(JSONObject.quote(Uri.fromFile(fl).toString()));
		sb.append("},\"options\":{\"tabSize\":");
		sb.append(tabSize);
		sb.append(",\"insertSpaces\":");
		sb.append(useSpace);
		sb.append("}}");
        tp = FORMAT;
		//Log.d(TAG, sb.toString());
		mSndr.send("textDocument/formatting", sb.toString(), FORMAT);
	}

	public void rangeFormatting(File fl, Range range, int tabSize, boolean useSpace) {
		StringBuilder sb = new StringBuilder("{\"textDocument\":{\"uri\":");
		sb.append(JSONObject.quote(Uri.fromFile(fl).toString()));
		sb.append("},\"range\":{\"start\":{\"line\":");
		sb.append(range.stl);
		sb.append(",\"character\":");
		sb.append(range.stc);
		sb.append("},\"end\":{\"line\":");
		sb.append(range.enl);
		sb.append(",\"character\":");
		sb.append(range.enc);
		sb.append("}},\"options\":{\"tabSize\":");
		sb.append(tabSize);
		sb.append(",\"insertSpaces\":");
		sb.append(useSpace);
		sb.append("}}");
        tp = FORMAT;
		mSndr.send("textDocument/rangeFormatting", sb.toString(), FORMAT);
	}

	public void documentHighlight(File fl, int l, int c) {
		StringBuilder sb = new StringBuilder("{\"textDocument\":{\"uri\":");
		sb.append(JSONObject.quote(Uri.fromFile(fl).toString()));
		sb.append("},\"position\":{\"line\":");
		sb.append(l);
		sb.append(",\"character\":");
		sb.append(c);
		sb.append("}}");
        tp = HIGHLIGHT;
		mSndr.send("textDocument/documentHighlight", sb.toString(), HIGHLIGHT);
	}

    public void codeAction(File fl, Range range, List<ErrSpan> diags) {
        StringBuilder sb = new StringBuilder("{\"textDocument\":{\"uri\":");
        sb.append(JSONObject.quote(Uri.fromFile(fl).toString()));
        sb.append("},\"range\":{\"start\":{\"line\":");
        sb.append(range.stl);
        sb.append(",\"character\":");
        sb.append(range.stc);
        sb.append("},\"end\":{\"line\":");
        sb.append(range.enl);
        sb.append(",\"character\":");
		sb.append(range.enc);
        sb.append("}},\"context\":{\"diagnostics\":[");
        for (ErrSpan er : diags) {
            sb.append("{\"range\":{\"start\":{\"line\":");
            sb.append(er.stl-1);
            sb.append(",\"character\":");
            sb.append(er.stc);
            sb.append("},\"end\":{\"line\":");
            sb.append(er.enl-1);
            sb.append(",\"character\":");
            sb.append(er.enc);
            sb.append("}},\"message\":");
            sb.append(JSONObject.quote(er.msg));
            sb.append(",\"severity\":");
            sb.append(er.severity+1);
            Diagnostic dg;
            if (er instanceof Diagnostic && (dg = (Diagnostic)er).code != null) {
                
                sb.append(",\"code\":");
                if (dg.code instanceof String)
                    sb.append(JSONObject.quote((String)dg.code));
                 else
                    sb.append(dg.code);
            }
            sb.append("},");
        }
        sb.setCharAt(sb.length()-1, ']');
        sb.append("}}");
        tp = EXECCMD;
        mSndr.send("textDocument/codeAction", sb.toString(), CODEACTION);
    }

    public void executeCommand(Command cmd) {
        StringBuilder sb = new StringBuilder("{\"command\":");
        sb.append(JSONObject.quote(cmd.command));
        sb.append(",\"arguments\":");
        sb.append(cmd.args);
        sb.append('}');
        mSndr.send("workspace/executeCommand", sb.toString(), EXECCMD);
    }

    public void reply(int id, String result) {
        StringBuilder sb = new StringBuilder("{\"jsonrpc\":\"2.0\",\"id\":");
        sb.append(id);
        sb.append(",\"result\":");
        sb.append(result);
        sb.append('}');
        mSndr.offer(sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    public void semanticTokensFull(File f) {
        StringBuilder sb = new StringBuilder("{\"textDocument\":{\"uri\":");
        sb.append(JSONObject.quote(Uri.fromFile(f).toString()));
        sb.append("}}");
        tp = SEMTOK;
        mSndr.send("textDocument/semanticTokens/full", sb.toString(), SEMTOK);
    }

    public void definition(File f, int l, int c) {
        StringBuilder sb = new StringBuilder("{\"textDocument\":{\"uri\":");
        sb.append(JSONObject.quote(Uri.fromFile(f).toString()));
        sb.append("},\"position\":{\"line\":");
        sb.append(l);
        sb.append(",\"character\":");
        sb.append(c);
        sb.append("}}");
        tp = DEFIN;
        mSndr.send("textDocument/definition", sb.toString(), DEFIN);
    }

    public void rename(File f, int l, int c, String newName) {
        StringBuilder sb = new StringBuilder("{\"textDocument\":{\"uri\":");
        sb.append(JSONObject.quote(Uri.fromFile(f).toString()));
        sb.append("},\"position\":{\"line\":");
        sb.append(l);
        sb.append(",\"character\":");
        sb.append(c);
        sb.append("},\"newName\":");
        sb.append(JSONObject.quote(newName));
        sb.append('}');
        tp = RENAM;
        mSndr.send("textDocument/rename", sb.toString(), RENAM);
    }

	public void shutdown() {
		mSndr.send("shutdown", "{}", 0);
	}

	public void exit() {
		mSndr.send("exit", "{}", -1);
	}

	public boolean isConnected() {
		return sk.isConnected();
	}

	class Sender extends LinkedBlockingQueue<byte[]> implements Runnable {
		public final void send(String cmd, Object hm, int id) {
			offer(wrap(cmd, hm, id).getBytes(StandardCharsets.UTF_8));
		}

		public synchronized void run() {
			try {
                OutputStream ow = sk.getOutputStream();
                for (;;) {
                    byte[] s = take();
                    if (s == TERM) {
                        break;
                    }
                    ow.write(CONTENTLEN);
                    ow.write((s.length+"\r\n\r\n").getBytes());
				    ow.write(s);
				    ow.flush();
                }
                sk.close();
			} catch (Exception ioe) {
				ioe.printStackTrace();
			} finally {
                clear();
            }
		}

        public Stream<byte[]> stream() {
            return null;
        }

        public Stream<byte[]> parallelStream() {
            return null;
        }
	}
}
