package br.unicamp.abwm.bilhar;

import static org.junit.jupiter.api.Assertions.assertTrue;

import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.abwm.bilhar.world.Recording;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Resumo do ./run sensor quando nenhum frame chega ao observador. */
class SensorDebugTest {

    @Test
    void resumoSemFramesNaoQuebraEExplicaOProvavelMotivo() {
        Recording rec = Recording.load(Path.of("src/test/resources/recordings/padrao"));
        SensorDebug debug = new SensorDebug();
        List<String> lines = debug.summary(List.of(), rec, new CameraSensorCodelet(rec), 1234);
        String text = String.join("\n", lines);
        assertTrue(text.contains("frames recebidos: 0 de " + rec.frames()), text);
        assertTrue(text.contains("ligacoes"), text);
        assertTrue(debug.table(List.of()).startsWith("   #"), "tabela vazia so com o cabecalho");
    }
}
