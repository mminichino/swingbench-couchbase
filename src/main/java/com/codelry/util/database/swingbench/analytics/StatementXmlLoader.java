package com.codelry.util.database.swingbench.analytics;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class StatementXmlLoader {
    private StatementXmlLoader() {
    }

    public static List<StatementDef> load(Path path) throws Exception {
        try (InputStream in = Files.newInputStream(path)) {
            return load(in);
        }
    }

    public static List<StatementDef> loadResource(String resource) throws Exception {
        InputStream in = StatementXmlLoader.class.getClassLoader().getResourceAsStream(resource);
        if (in == null) {
            throw new IllegalArgumentException("Missing resource: " + resource);
        }
        try (in) {
            return load(in);
        }
    }

    public static List<StatementDef> load(InputStream in) throws Exception {
        Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(in);
        NodeList nodes = doc.getElementsByTagName("SQLStatement");
        List<StatementDef> list = new ArrayList<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            Element el = (Element) nodes.item(i);
            StatementDef def = new StatementDef();
            def.id = text(el, "id");
            def.name = text(el, "name");
            def.shortName = text(el, "shortname");
            if (def.shortName == null || def.shortName.isBlank()) {
                def.shortName = "Q" + def.id;
            }
            def.sql = text(el, "sql");
            String en = text(el, "enabled");
            def.enabled = en == null || Boolean.parseBoolean(en);
            NodeList params = el.getElementsByTagName("parameter");
            for (int p = 0; p < params.getLength(); p++) {
                Element pe = (Element) params.item(p);
                StatementDef.ParameterDef pd = new StatementDef.ParameterDef();
                pd.id = text(pe, "id");
                pd.datatype = text(pe, "datatype");
                String qs = text(pe, "quotestring");
                pd.quoteString = qs == null || Boolean.parseBoolean(qs);
                Element random = first(pe, "randomvalues");
                if (random != null) {
                    String sv = text(random, "startvalue");
                    String ev = text(random, "endvalue");
                    if (sv != null) {
                        pd.startValue = Integer.parseInt(sv.trim());
                    }
                    if (ev != null) {
                        pd.endValue = Integer.parseInt(ev.trim());
                    }
                }
                Element enumEl = first(pe, "enumerationvalues");
                if (enumEl != null) {
                    String pv = text(enumEl, "possiblevalues");
                    if (pv != null) {
                        for (String v : pv.split(",")) {
                            pd.enumerationValues.add(v.trim());
                        }
                    }
                }
                def.parameters.add(pd);
            }
            if (def.sql != null && !def.sql.isBlank() && def.enabled) {
                list.add(def);
            }
        }
        return list;
    }

    private static String text(Element parent, String tag) {
        NodeList nl = parent.getElementsByTagName(tag);
        if (nl.getLength() == 0) {
            return null;
        }
        return nl.item(0).getTextContent();
    }

    private static Element first(Element parent, String tag) {
        NodeList nl = parent.getElementsByTagName(tag);
        return nl.getLength() == 0 ? null : (Element) nl.item(0);
    }
}
