package br.unicamp.abwm.bilhar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.util.List;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import org.junit.jupiter.api.Test;

/**
 * As abas do {@link DebugRun} cabem numa linha so, inclusive as oito do
 * depurador completo e com "Resumo" virando "Resumo (fim)"; com as abas da F8
 * a largura preferida continua a do conteudo.
 */
class DebugRunTabsTest {

    static JTabbedPane tabs(List<String> titles) {
        JTabbedPane tabs = DebugRun.singleRowTabs();
        for (String t : titles) {
            JPanel content = new JPanel();
            content.setPreferredSize(new Dimension(700, 260));
            tabs.addTab(t, content);
        }
        return tabs;
    }

    static int runsAtPreferredWidth(JTabbedPane tabs) {
        Dimension d = tabs.getPreferredSize();
        tabs.setSize(d);
        tabs.doLayout();
        tabs.getUI().getTabBounds(tabs, tabs.getTabCount() - 1);
        return tabs.getTabRunCount();
    }

    @Test
    void asOitoAbasDoCompletoCabemNumaLinha() {
        List<String> titles = new java.util.ArrayList<>();
        titles.add(CompleteDebug.TABS.get(0));
        titles.add("Idea");
        titles.add("Idea (texto)");
        titles.addAll(CompleteDebug.TABS.subList(1, CompleteDebug.TABS.size()));
        titles.add("Resumo");
        JTabbedPane tabs = tabs(titles);
        assertEquals(1, runsAtPreferredWidth(tabs), "oito abas numa linha");
        tabs.setTitleAt(tabs.getTabCount() - 1, "Resumo (fim)");
        tabs.doLayout();
        assertEquals(1, tabs.getTabRunCount(), "continua numa linha com Resumo (fim)");
    }

    @Test
    void comAsAbasDaF8ALarguraEADoConteudo() {
        JTabbedPane tabs = tabs(List.of("Idea", "Idea (texto)", "Causal Episodes", "Causal Episodes previstos", "Resumo"));
        int width = tabs.getPreferredSize().width;
        assertTrue(width <= 700 + 20, "largura do conteudo (700 mais bordas): " + width);
        assertEquals(1, runsAtPreferredWidth(tabs));
    }
}
