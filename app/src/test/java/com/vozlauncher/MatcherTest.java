package com.vozlauncher;

import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;

public class MatcherTest {
    final List<List<String>> cmds = Arrays.asList(
        Arrays.asList("dibujos", "ver dibujos"), Arrays.asList("juegos"),
        Arrays.asList("juegos de coches"), Arrays.asList("música"), Arrays.asList("youtube", "yutub"));
    int m(String... h) { return Matcher.best(Arrays.asList(h), cmds); }

    @Test public void exact() { assertEquals(0, m("dibujos")); assertEquals(3, m("musica")); }
    @Test public void insideSentence() { assertEquals(1, m("quiero los juegos")); }
    @Test public void longestWins() { assertEquals(2, m("juegos de coches")); }
    @Test public void childish() { assertEquals(0, m("bibujos")); assertEquals(1, m("fuegos")); }
    @Test public void split() { assertEquals(4, m("yu tub")); }
    @Test public void alternatives() { assertEquals(3, m("rusia", "música")); }
    @Test public void unrelated() { assertEquals(-1, m("mañana llueve")); assertEquals(-1, m("")); assertEquals(-1, m("hola")); }
    @Test public void versions() {
        assertTrue(Matcher.newer("v2.1", "2.0")); assertTrue(Matcher.newer("v2.10", "2.9"));
        assertFalse(Matcher.newer("v2.0", "2.0")); assertFalse(Matcher.newer("v1.9", "2.0"));
    }
}
