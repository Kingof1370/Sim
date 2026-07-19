package com.modsim.android;

import static org.junit.Assert.*;

import com.modsim.android.core.*;
import com.modsim.android.models.*;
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
        assertEquals(feed.getSolidDensity(), product.getSolidDensity(), 0.001);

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

    @Test
    public void testNewCrusherGrindingModels() {
        double[] feedPsd = new double[Stream.NUM_SIZE_CLASSES];
        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            feedPsd[i] = (i >= 12) ? 100.0 : 15.0;
        }

        Stream feed = new Stream("Feed_Unit", 150.0, 50.0, 2.7, feedPsd);

        // 1. Gyratory Crusher
        GyratoryCrusherModel gyratory = new GyratoryCrusherModel("Gyratory_01");
        Stream outGyratory = new Stream("Out_Gyratory");
        List<Stream> inG = new ArrayList<>(); inG.add(feed);
        List<Stream> outG = new ArrayList<>(); outG.add(outGyratory);
        gyratory.simulate(inG, outG);
        assertEquals(150.0, outGyratory.getSolidFlowRate(), 0.001);
        assertEquals(50.0, outGyratory.getWaterFlowRate(), 0.001);
        assertTrue(outGyratory.getPsd()[12] >= feed.getPsd()[12]);

        // 2. Cone Crusher
        ConeCrusherModel cone = new ConeCrusherModel("Cone_01");
        Stream outCone = new Stream("Out_Cone");
        List<Stream> inC = new ArrayList<>(); inC.add(feed);
        List<Stream> outC = new ArrayList<>(); outC.add(outCone);
        cone.simulate(inC, outC);
        assertEquals(150.0, outCone.getSolidFlowRate(), 0.001);
        assertTrue(outCone.getPsd()[12] >= feed.getPsd()[12]);

        // 3. Autogenous Mill
        AutogenousMillModel sagm = new AutogenousMillModel("SAG_01");
        Stream outSAG = new Stream("Out_SAG");
        List<Stream> inS = new ArrayList<>(); inS.add(feed);
        List<Stream> outS = new ArrayList<>(); outS.add(outSAG);
        sagm.simulate(inS, outS);
        assertEquals(150.0, outSAG.getSolidFlowRate(), 0.001);
        assertTrue(outSAG.getPsd()[5] >= feed.getPsd()[5]);

        // 4. HPGR
        HighPressureGrindingRoll hpgr = new HighPressureGrindingRoll("HPGR_01");
        Stream outHPGR = new Stream("Out_HPGR");
        List<Stream> inH = new ArrayList<>(); inH.add(feed);
        List<Stream> outH = new ArrayList<>(); outH.add(outHPGR);
        hpgr.simulate(inH, outH);
        assertEquals(150.0, outHPGR.getSolidFlowRate(), 0.001);
        assertTrue(outHPGR.getPsd()[10] >= feed.getPsd()[10]);
    }

    @Test
    public void testCycloneMineralDensityClassification() {
        double[] feedPsd = new double[Stream.NUM_SIZE_CLASSES];
        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            feedPsd[i] = (i * 100.0) / (Stream.NUM_SIZE_CLASSES - 1);
        }

        // 100 t/h feed: 10 t/h Valuables, 20 t/h Pyrite, 70 t/h Quartz
        double[] compFlows = {10.0, 20.0, 70.0};
        Stream feed = new Stream("Feed_Cyclone", 100.0, 100.0, compFlows, feedPsd);

        CycloneModel cyclone = new CycloneModel("Cyclone_Test");
        Stream underflow = new Stream("Underflow");
        Stream overflow = new Stream("Overflow");

        List<Stream> inputs = new ArrayList<>(); inputs.add(feed);
        List<Stream> outputs = new ArrayList<>();
        outputs.add(underflow);
        outputs.add(overflow);

        cyclone.simulate(inputs, outputs);

        // Verify solid mass conservation
        assertEquals(100.0, underflow.getSolidFlowRate() + overflow.getSolidFlowRate(), 0.01);
        // Verify water conservation
        assertEquals(100.0, underflow.getWaterFlowRate() + overflow.getWaterFlowRate(), 0.01);

        // Verify component flows conservation
        double[] uComp = underflow.getComponentFlows();
        double[] oComp = overflow.getComponentFlows();
        for (int c = 0; c < Stream.NUM_COMPONENTS; c++) {
            assertEquals(compFlows[c], uComp[c] + oComp[c], 0.01);
        }

        // Verify density classification: heavy mineral recovery to underflow is higher
        double recValuables = uComp[0] / compFlows[0]; // density 4.2
        double recPyrite = uComp[1] / compFlows[1];    // density 4.8
        double recQuartz = uComp[2] / compFlows[2];    // density 2.65

        assertTrue("Heavier Pyrite should have higher recovery than Quartz", recPyrite > recQuartz);
        assertTrue("Heavier Valuables should have higher recovery than Quartz", recValuables > recQuartz);
    }

    @Test
    public void testGravitySeparationModels() {
        double[] feedPsd = new double[Stream.NUM_SIZE_CLASSES];
        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            feedPsd[i] = (i * 100.0) / (Stream.NUM_SIZE_CLASSES - 1);
        }

        // Feed: 100 t/h solids (5 t/h Valuables, 15 t/h Pyrite, 80 t/h Quartz)
        double[] compFlows = {5.0, 15.0, 80.0};
        Stream feed = new Stream("Feed_Gravity", 100.0, 100.0, compFlows, feedPsd);

        // 1. Dense Medium Cyclone (DMCY)
        DenseMediumCyclone dmcy = new DenseMediumCyclone("DMCY_01");
        Stream dmUnder = new Stream("DM_Under");
        Stream dmOver = new Stream("DM_Over");
        List<Stream> inputs = new ArrayList<>(); inputs.add(feed);
        List<Stream> outputs = new ArrayList<>(); outputs.add(dmUnder); outputs.add(dmOver);
        dmcy.simulate(inputs, outputs);

        assertEquals(100.0, dmUnder.getSolidFlowRate() + dmOver.getSolidFlowRate(), 0.01);
        assertTrue("DMCY underflow should recover more Pyrite than Quartz",
                dmUnder.getComponentFlows()[1] / 15.0 > dmUnder.getComponentFlows()[2] / 80.0);

        // 2. Elutriator (ELUT)
        ElutriatorModel elut = new ElutriatorModel("ELUT_01");
        Stream elutUnder = new Stream("ELUT_Under");
        Stream elutOver = new Stream("ELUT_Over");
        List<Stream> outputsE = new ArrayList<>(); outputsE.add(elutUnder); outputsE.add(elutOver);
        elut.simulate(inputs, outputsE);

        assertEquals(100.0, elutUnder.getSolidFlowRate() + elutOver.getSolidFlowRate(), 0.01);
        assertTrue("Elutriator underflow should recover more Valuables than Quartz",
                elutUnder.getComponentFlows()[0] / 5.0 > elutUnder.getComponentFlows()[2] / 80.0);

        // 3. Spiral Concentrator (SPIR)
        SpiralModel spiral = new SpiralModel("SPIR_01");
        Stream spirConc = new Stream("SPIR_Conc");
        Stream spirTail = new Stream("SPIR_Tail");
        List<Stream> outputsS = new ArrayList<>(); outputsS.add(spirConc); outputsS.add(spirTail);
        spiral.simulate(inputs, outputsS);

        assertEquals(100.0, spirConc.getSolidFlowRate() + spirTail.getSolidFlowRate(), 0.01);
        assertTrue("Spiral concentrate should recover more Pyrite than Quartz",
                spirConc.getComponentFlows()[1] / 15.0 > spirConc.getComponentFlows()[2] / 80.0);

        // 4. Jig Separator (SJIG)
        JigModel jig = new JigModel("JIG_01");
        Stream jigConc = new Stream("JIG_Conc");
        Stream jigTail = new Stream("JIG_Tail");
        List<Stream> outputsJ = new ArrayList<>(); outputsJ.add(jigConc); outputsJ.add(jigTail);
        jig.simulate(inputs, outputsJ);

        assertEquals(100.0, jigConc.getSolidFlowRate() + jigTail.getSolidFlowRate(), 0.01);
        assertTrue("Jig concentrate should recover more Valuables than Quartz",
                jigConc.getComponentFlows()[0] / 5.0 > jigConc.getComponentFlows()[2] / 80.0);
    }

    @Test
    public void testFlotationKineticsModel() {
        double[] feedPsd = new double[Stream.NUM_SIZE_CLASSES];
        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            feedPsd[i] = (i * 100.0) / (Stream.NUM_SIZE_CLASSES - 1);
        }

        // Feed: 100 t/h solids (15 t/h Valuables, 25 t/h Pyrite, 60 t/h Quartz)
        double[] compFlows = {15.0, 25.0, 60.0};
        Stream feed = new Stream("Feed_Flotation", 100.0, 200.0, compFlows, feedPsd);

        FlotationModel flotation = new FlotationModel("Float_01");
        Stream concentrate = new Stream("Concentrate");
        Stream tailings = new Stream("Tailings");

        List<Stream> inputs = new ArrayList<>(); inputs.add(feed);
        List<Stream> outputs = new ArrayList<>(); outputs.add(concentrate); outputs.add(tailings);

        flotation.simulate(inputs, outputs);

        // Verify solid & water mass conservation
        assertEquals(100.0, concentrate.getSolidFlowRate() + tailings.getSolidFlowRate(), 0.01);
        assertEquals(200.0, concentrate.getWaterFlowRate() + tailings.getWaterFlowRate(), 0.01);

        // Verify mineral recovery: Valuables (chalcopyrite) > Pyrite > Quartz (gangue)
        double[] concComp = concentrate.getComponentFlows();
        double recValuables = concComp[0] / compFlows[0];
        double recPyrite = concComp[1] / compFlows[1];
        double recQuartz = concComp[2] / compFlows[2];

        assertTrue("Valuables recovery should be higher than Pyrite", recValuables > recPyrite);
        assertTrue("Pyrite recovery should be higher than Quartz", recPyrite > recQuartz);
        assertTrue("Quartz recovery should be very low (entrainment only)", recQuartz < 0.15);
    }

    @Test
    public void testFlowsheetSerialization() {
        Flowsheet original = new Flowsheet();

        // Add a crusher
        ConeCrusherModel crusher = new ConeCrusherModel("Crush_X");
        crusher.setX(150.0f);
        crusher.setY(220.0f);
        double[] params = crusher.getParameters();
        params[0] = 18.5; // Custom CSS
        crusher.setParameters(params);
        original.addUnit(crusher);

        // Add a screen
        ScreenModel screen = new ScreenModel("Screen_Y");
        screen.setX(400.0f);
        screen.setY(310.0f);
        original.addUnit(screen);

        // Add a connection stream
        Stream connection = new Stream("Stream_Conn");
        connection.setSourceUnitId("Crush_X");
        connection.setDestUnitId("Screen_Y");
        original.addStream(connection);

        // Serialize
        String json = FlowsheetSerializer.serialize(original);
        assertNotNull(json);
        assertTrue(json.contains("Crush_X"));
        assertTrue(json.contains("Screen_Y"));
        assertTrue(json.contains("Stream_Conn"));

        // Deserialize
        Flowsheet reconstructed = FlowsheetSerializer.deserialize(json);
        assertNotNull(reconstructed);

        // Verify restored units
        assertEquals(2, reconstructed.getUnits().size());
        UnitModel restoredCrusher = reconstructed.getUnits().get("Crush_X");
        assertNotNull(restoredCrusher);
        assertEquals("CRSH", restoredCrusher.getType());
        assertEquals(150.0f, restoredCrusher.getX(), 0.01f);
        assertEquals(220.0f, restoredCrusher.getY(), 0.01f);
        assertEquals(18.5, restoredCrusher.getParameters()[0], 0.01);

        // Verify restored streams
        assertEquals(1, reconstructed.getStreams().size());
        Stream restoredStream = reconstructed.getStreams().get("Stream_Conn");
        assertNotNull(restoredStream);
        assertEquals("Crush_X", restoredStream.getSourceUnitId());
        assertEquals("Screen_Y", restoredStream.getDestUnitId());
    }

    @Test
    public void testClosedLoopGrindingFlotationCircuit() {
        Flowsheet circuit = new Flowsheet();

        // 1. Add Units: fresh feed enters the Mixer
        ConveyorModel freshMixer = new ConveyorModel("FEED_Mixer");
        AutogenousMillModel sagMill = new AutogenousMillModel("SAG_Mill");
        CycloneModel cyclone = new CycloneModel("Cyclone");
        FlotationModel floatBank = new FlotationModel("Flotation_Bank");

        circuit.addUnit(freshMixer);
        circuit.addUnit(sagMill);
        circuit.addUnit(cyclone);
        circuit.addUnit(floatBank);

        // 2. Add connecting streams
        // Stream 1: Mixer to SAG Mill
        Stream sMix = new Stream("Stream_Mixer_to_SAG");
        sMix.setSourceUnitId("FEED_Mixer");
        sMix.setDestUnitId("SAG_Mill");
        circuit.addStream(sMix);

        // Stream 2: SAG_Mill to Cyclone
        Stream s1 = new Stream("Stream_SAG_to_Cyc");
        s1.setSourceUnitId("SAG_Mill");
        s1.setDestUnitId("Cyclone");
        circuit.addStream(s1);

        // Stream 3: Cyclone Underflow (Recycle) back to the fresh feed Mixer
        Stream s2 = new Stream("Stream_Cyc_to_SAG_Recycle");
        s2.setSourceUnitId("Cyclone");
        s2.setDestUnitId("FEED_Mixer");
        circuit.addStream(s2);

        // Stream 4: Cyclone Overflow to Flotation_Bank
        Stream s3 = new Stream("Stream_Cyc_to_Float");
        s3.setSourceUnitId("Cyclone");
        s3.setDestUnitId("Flotation_Bank");
        circuit.addStream(s3);

        // Stream 4: Flotation Concentrate
        Stream sConc = new Stream("Stream_Concentrate");
        sConc.setSourceUnitId("Flotation_Bank");
        circuit.addStream(sConc);

        // Stream 5: Flotation Tailings
        Stream sTails = new Stream("Stream_Tailings");
        sTails.setSourceUnitId("Flotation_Bank");
        circuit.addStream(sTails);

        // Set high quality multi-component feed stream
        // 100 t/h: 8 t/h Valuables, 12 t/h Pyrite, 80 t/h Quartz
        double[] compFlows = {8.0, 12.0, 80.0};
        double[] feedPsd = new double[Stream.NUM_SIZE_CLASSES];
        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            feedPsd[i] = (i * 100.0) / (Stream.NUM_SIZE_CLASSES - 1);
        }
        Stream feed = new Stream("FEED", 100.0, 150.0, compFlows, feedPsd);
        circuit.setFeedStream(feed);

        // 3. Solve Flowsheet
        boolean solved = FlowsheetSolver.solve(circuit);
        System.out.println("SOLVED STATUS: " + solved);
        for (Stream s : circuit.getStreams().values()) {
            System.out.println("Stream " + s.getId() + " [Source=" + s.getSourceUnitId() + ", Dest=" + s.getDestUnitId() + "]: Solid=" + s.getSolidFlowRate() + ", Water=" + s.getWaterFlowRate());
        }
        System.out.println("Global Feed: Solid=" + circuit.getFeedStream().getSolidFlowRate() + ", Water=" + circuit.getFeedStream().getWaterFlowRate());

        assertTrue("Closed-loop circuit solver must succeed", solved);

        // 4. Assert total mass conservation across the entire plant boundary:
        // Feed Solids (100 t/h) = Concentrate Solids + Tailings Solids
        double inputSolids = circuit.getFeedStream().getSolidFlowRate();
        double outputSolids = sConc.getSolidFlowRate() + sTails.getSolidFlowRate();
        assertEquals(inputSolids, outputSolids, 0.05);

        // Feed Water (150 m³/h) = Concentrate Water + Tailings Water
        double inputWater = circuit.getFeedStream().getWaterFlowRate();
        double outputWater = sConc.getWaterFlowRate() + sTails.getWaterFlowRate();
        assertEquals(inputWater, outputWater, 0.05);

        // Valuable components must be fully conserved
        double inputValuable = compFlows[0];
        double outputValuable = sConc.getComponentFlows()[0] + sTails.getComponentFlows()[0];
        assertEquals(inputValuable, outputValuable, 0.05);

        // Since valuables float highly and gangue stays in tails:
        // Recovery of valuables in concentrate must be higher than quartz
        double recVal = sConc.getComponentFlows()[0] / inputValuable;
        double recQuartz = sConc.getComponentFlows()[2] / compFlows[2];
        assertTrue("Valuables must be concentrated preferentially compared to quartz", recVal > recQuartz);
    }
}
