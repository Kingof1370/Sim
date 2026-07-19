package com.modsim.android;

import static org.junit.Assert.*;

import com.modsim.android.core.Flowsheet;
import com.modsim.android.core.FlowsheetSolver;
import com.modsim.android.core.Stream;
import com.modsim.android.models.CrusherModel;
import com.modsim.android.models.ScreenModel;
import java.util.ArrayList;
import java.util.List;
import org.junit.Before;
import org.junit.Test;

public class SimulationTest {

    private Flowsheet flowsheet;

    @Before
    public void setUp() {
        flowsheet = new Flowsheet();
    }

    @Test
    public void testStreamInitialization() {
        Stream stream = new Stream("TestStream");
        assertEquals("TestStream", stream.getId());
        assertEquals(0.0, stream.getSolidFlowRate(), 0.001);
        assertEquals(0.0, stream.getWaterFlowRate(), 0.001);
        assertEquals(2.7, stream.getSolidDensity(), 0.001);
        assertEquals(100.0, stream.getPsd()[Stream.NUM_SIZE_CLASSES - 1], 0.001);
        assertEquals(0.0, stream.getPercentSolids(), 0.001);
    }

    @Test
    public void testCrusherModelSimulation() {
        CrusherModel crusher = new CrusherModel("Crusher_Test");

        // Define a coarse feed PSD
        double[] feedPsd = new double[Stream.NUM_SIZE_CLASSES];
        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            // High passing only for very large sizes (coarse material)
            feedPsd[i] = (i >= 11) ? 100.0 : 10.0;
        }

        Stream feed = new Stream("FeedStream", 120.0, 40.0, 2.7, feedPsd);
        Stream product = new Stream("ProductStream");

        List<Stream> inputs = new ArrayList<>();
        inputs.add(feed);

        List<Stream> outputs = new ArrayList<>();
        outputs.add(product);

        // Run simulation
        crusher.simulate(inputs, outputs);

        // Assert mass conservation
        assertEquals(120.0, product.getSolidFlowRate(), 0.001);
        assertEquals(40.0, product.getWaterFlowRate(), 0.001);
        assertEquals(2.7, product.getSolidDensity(), 0.001);

        // The product PSD should have more fines (higher % passing) at lower size classes than feed PSD
        assertTrue(product.getPsd()[5] >= feed.getPsd()[5]);
    }

    @Test
    public void testScreenModelSimulation() {
        ScreenModel screen = new ScreenModel("Screen_Test");

        // Set screen gap/mesh to 5.0 mm (size class 10 is 5.0 mm)
        double[] params = screen.getParameters();
        params[0] = 5.0;
        screen.setParameters(params);

        double[] feedPsd = new double[Stream.NUM_SIZE_CLASSES];
        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            feedPsd[i] = (i * 100.0) / (Stream.NUM_SIZE_CLASSES - 1);
        }

        Stream feed = new Stream("FeedStream", 100.0, 200.0, 2.7, feedPsd);
        Stream oversize = new Stream("OversizeStream");
        Stream undersize = new Stream("UndersizeStream");

        List<Stream> inputs = new ArrayList<>();
        inputs.add(feed);

        List<Stream> outputs = new ArrayList<>();
        outputs.add(oversize);
        outputs.add(undersize);

        // Run simulation
        screen.simulate(inputs, outputs);

        // Verify mass balance: feed solid flow = oversize solid + undersize solid
        double totalOutputSolids = oversize.getSolidFlowRate() + undersize.getSolidFlowRate();
        assertEquals(100.0, totalOutputSolids, 0.01);

        // Verify water balance: feed water = oversize water + undersize water
        double totalOutputWater = oversize.getWaterFlowRate() + undersize.getWaterFlowRate();
        assertEquals(200.0, totalOutputWater, 0.01);

        // Oversize PSD should have less fines (lower % passing) than undersize PSD
        assertTrue(oversize.getPsd()[4] <= undersize.getPsd()[4]);
    }

    @Test
    public void testFlowsheetSolverDirectCircuit() {
        // Build a direct circuit: Crusher -> Screen
        CrusherModel crusher = new CrusherModel("Crusher_01");
        ScreenModel screen = new ScreenModel("Screen_01");

        flowsheet.addUnit(crusher);
        flowsheet.addUnit(screen);

        // Connect Crusher to Screen
        Stream s1 = new Stream("S_1");
        s1.setSourceUnitId("Crusher_01");
        s1.setDestUnitId("Screen_01");
        flowsheet.addStream(s1);

        // Screen output streams
        Stream sOversize = new Stream("S_Oversize");
        sOversize.setSourceUnitId("Screen_01");
        flowsheet.addStream(sOversize);

        Stream sUndersize = new Stream("S_Undersize");
        sUndersize.setSourceUnitId("Screen_01");
        flowsheet.addStream(sUndersize);

        // Run solver
        boolean success = FlowsheetSolver.solve(flowsheet);
        assertTrue(success);

        // Total solids fed to the flowsheet (100 t/h from default feed stream)
        double feedSolids = flowsheet.getFeedStream().getSolidFlowRate();
        double outputSolids = sOversize.getSolidFlowRate() + sUndersize.getSolidFlowRate();

        assertEquals(feedSolids, outputSolids, 0.01);
    }
}
