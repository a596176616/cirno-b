package org.sakion.rekernel;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * ReKernel 内核事件解析器（AsciiView / KvScan）的 JVM 单元测试。
 * 说明：resolver 通过 HANDLER.post 异步回调，stub 模式下 post 不执行，
 * 因此 resolver 仅验证"畸形输入不抛异常"，字段提取正确性由 KvScan 用例覆盖。
 */
public class ReKernelParserTest {

    private static ReKernel.AsciiView viewOf(String text) {
        return new ReKernel.AsciiView().set(
                ByteBuffer.wrap(text.getBytes(StandardCharsets.UTF_8)),
                0, text.getBytes(StandardCharsets.UTF_8).length);
    }

    // ---- AsciiView ----

    @Test
    public void asciiView_basicAccessors() {
        ReKernel.AsciiView v = viewOf("abc");
        assertEquals(3, v.length());
        assertEquals('a', v.charAt(0));
        assertEquals('c', v.charAt(2));
        assertEquals("ab", v.substring(0, 2));
        assertEquals("abc", v.toString());
    }

    @Test
    public void asciiView_indexOf() {
        ReKernel.AsciiView v = viewOf("type=Binder,code=5");
        assertEquals(0, v.indexOf("type"));
        assertEquals(12, v.indexOf("code"));
        assertEquals(-1, v.indexOf("nope"));
        assertEquals(4, v.indexOf("="));
    }

    @Test
    public void asciiView_lastIndexOf() {
        ReKernel.AsciiView v = viewOf("a,b,c");
        assertEquals(4, v.lastIndexOf('c'));
        assertEquals(3, v.lastIndexOf(','));
    }

    @Test
    public void asciiView_multibyteUtf8_charAtByByte() {
        // "琪" UTF-8 三字节 E7 90 AA；AsciiView 按字节 charAt
        byte[] bytes = "琪".getBytes(StandardCharsets.UTF_8);
        ReKernel.AsciiView v = new ReKernel.AsciiView().set(ByteBuffer.wrap(bytes), 0, bytes.length);
        assertEquals(3, v.length());
        assertEquals((char) 0xE7, v.charAt(0));
        assertEquals((char) 0x90, v.charAt(1));
        assertEquals((char) 0xAA, v.charAt(2));
    }

    @Test
    public void asciiView_emptyView() {
        ReKernel.AsciiView v = new ReKernel.AsciiView().set(ByteBuffer.wrap(new byte[0]), 0, 0);
        assertEquals(0, v.length());
        assertEquals("", v.toString());
        assertEquals(-1, v.indexOf("x"));
    }

    // ---- KvScan ----

    @Test
    public void kvScan_parsesKeyValuePairs() {
        ReKernel.AsciiView v = viewOf("type=Binder,oneway=1,code=5,target=1000");
        ReKernel.KvScan kv = v.scanner(0, v.length());

        assertTrue(kv.has("type"));
        assertTrue(kv.valueIs("Binder"));
        assertEquals("Binder", kv.get("type"));

        assertTrue(kv.has("oneway"));
        assertEquals(1, kv.getInt("oneway"));
        assertTrue(kv.has("code"));
        assertEquals(5, kv.getInt("code"));
        assertEquals(1000, kv.getInt("target"));
    }

    @Test
    public void kvScan_missingKey() {
        ReKernel.AsciiView v = viewOf("type=Binder");
        ReKernel.KvScan kv = v.scanner(0, v.length());

        assertFalse(kv.has("missing"));
        assertEquals(-1, kv.getInt("missing"));
        assertFalse(kv.valueIs("Binder")); // 未命中 key 时 valueIs 读旧区段，不崩溃
        assertEquals("", kv.getOrEmpty("missing"));
        assertEquals(null, kv.get("missing"));
    }

    @Test
    public void kvScan_spacesAroundValues() {
        ReKernel.AsciiView v = viewOf("type = Binder , oneway = 1");
        ReKernel.KvScan kv = v.scanner(0, v.length());

        assertTrue(kv.has("type"));
        assertTrue(kv.valueIs("Binder"));
        assertTrue(kv.has("oneway"));
        assertEquals(1, kv.getInt("oneway"));
    }

    @Test
    public void kvScan_emptyValue() {
        // 实现边界：'='后紧跟','（空值）时 eq+1 < i 不成立，该 key 不会被识别
        ReKernel.AsciiView v = viewOf("rpc_name=,code=7");
        ReKernel.KvScan kv = v.scanner(0, v.length());

        assertFalse(kv.has("rpc_name"));
        assertEquals(7, kv.getInt("code"));
    }

    @Test
    public void kvScan_scannerSubRange() {
        // resolver 使用 indexOf("type") 到 lastIndexOf(';') 之间的区间
        ReKernel.AsciiView v = viewOf("prefix,type=Signal;suffix");
        int from = v.indexOf("type");
        int to = v.lastIndexOf(';');
        ReKernel.KvScan kv = v.scanner(from, to);

        assertTrue(kv.has("type"));
        assertTrue(kv.valueIs("Signal"));
    }

    // ---- resolver 容错（异步回调 stub 下不执行，只验证不抛异常）----

    private static ReKernel.Callback noopCallback() {
        return new ReKernel.Callback() {
            @Override public void disconnected(Category category) { }
            @Override public void exception(Exception exception) { }
            @Override public void binder(int type, boolean oneway, int fromUid, int fromPid, int targetUid, int targetPid, String rpcName, int code) { }
            @Override public void signal(int signal, int killerUid, int killerPid, int targetUid, int targetPid) { }
            @Override public void network(int proto, int targetUid, int dataLen) { }
        };
    }

    @Test
    public void resolver_unknownType_noCrash() {
        ReKernel.AsciiView v = viewOf("type=Unknown,x=1;");
        ReKernel.resolver(ReKernel.Callback.Category.eBPF, v, noopCallback());
    }

    @Test
    public void resolver_binderWithoutType_noCrash() {
        ReKernel.AsciiView v = viewOf("type=Binder;");
        ReKernel.resolver(ReKernel.Callback.Category.eBPF, v, noopCallback());
    }

    @Test
    public void resolver_emptyData_noCrash() {
        ReKernel.AsciiView v = viewOf("");
        ReKernel.resolver(ReKernel.Callback.Category.eBPF, v, noopCallback());
    }

    @Test
    public void resolver_missingType_noCrash() {
        ReKernel.AsciiView v = viewOf("key=value,other=2;");
        ReKernel.resolver(ReKernel.Callback.Category.Generic, v, noopCallback());
    }
}