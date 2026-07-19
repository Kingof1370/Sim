package com.modsim.android.ui;

import android.app.AlertDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.modsim.android.R;
import com.modsim.android.core.Flowsheet;
import com.modsim.android.core.FlowsheetSolver;
import com.modsim.android.core.Stream;
import com.modsim.android.models.*;

public class MainActivity extends AppCompatActivity implements FlowsheetView.OnNodeSelectedListener, UnitConfigDialog.OnParamsSavedListener {

    private Flowsheet flowsheet;
    private FlowsheetView flowsheetView;
    private ReportsFragment reportsFragment;

    // Tabs
    private View flowsheetContainer;
    private View feedStreamContainer;
    private View reportsContainer;

    private Button tabFlowsheetBtn;
    private Button tabFeedBtn;
    private Button tabReportsBtn;

    // Feed Inputs
    private EditText etFeedSolidRate;
    private EditText etFeedWaterRate;
    private EditText etFeedSolidDensity;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        flowsheet = new Flowsheet();

        // Bind Views
        flowsheetView = findViewById(R.id.flowsheet_view);
        flowsheetView.setFlowsheet(flowsheet);
        flowsheetView.setOnNodeSelectedListener(this);

        reportsFragment = new ReportsFragment(findViewById(R.id.content_container), flowsheet);

        flowsheetContainer = findViewById(R.id.flowsheet_container);
        feedStreamContainer = findViewById(R.id.feed_stream_container);
        reportsContainer = findViewById(R.id.reports_container);

        tabFlowsheetBtn = findViewById(R.id.tab_flowsheet_btn);
        tabFeedBtn = findViewById(R.id.tab_feed_btn);
        tabReportsBtn = findViewById(R.id.tab_reports_btn);

        etFeedSolidRate = findViewById(R.id.feed_solid_rate_input);
        etFeedWaterRate = findViewById(R.id.feed_water_rate_input);
        etFeedSolidDensity = findViewById(R.id.feed_solid_density_input);

        // Populate default demo industrial circuit
        populateDemoCircuit();

        // Set Tab listeners
        tabFlowsheetBtn.setOnClickListener(v -> switchTab(0));
        tabFeedBtn.setOnClickListener(v -> switchTab(1));
        tabReportsBtn.setOnClickListener(v -> switchTab(2));

        // Setup actions
        Button btnAddUnit = findViewById(R.id.btn_add_unit);
        btnAddUnit.setOnClickListener(v -> showAddUnitDialog());

        Button btnAddStream = findViewById(R.id.btn_add_stream);
        btnAddStream.setOnClickListener(v -> showAddStreamDialog());

        Button btnClear = findViewById(R.id.btn_clear);
        btnClear.setOnClickListener(v -> {
            flowsheet.clear();
            flowsheetView.setFlowsheet(flowsheet);
            reportsFragment.updateReports();
            Toast.makeText(this, "فلوشیت کاملاً پاکسازی شد", Toast.LENGTH_SHORT).show();
        });

        Button btnRun = findViewById(R.id.btn_run_simulation);
        btnRun.setOnClickListener(v -> runSimulation());

        Button btnEditPsd = findViewById(R.id.btn_edit_feed_psd);
        btnEditPsd.setOnClickListener(v -> showEditFeedPsdDialog());
    }

    private void switchTab(int tabIdx) {
        flowsheetContainer.setVisibility(tabIdx == 0 ? View.VISIBLE : View.GONE);
        feedStreamContainer.setVisibility(tabIdx == 1 ? View.VISIBLE : View.GONE);
        reportsContainer.setVisibility(tabIdx == 2 ? View.VISIBLE : View.GONE);

        tabFlowsheetBtn.setTextColor(tabIdx == 0 ? getResources().getColor(R.color.white) : getResources().getColor(R.color.teal_200));
        tabFeedBtn.setTextColor(tabIdx == 1 ? getResources().getColor(R.color.white) : getResources().getColor(R.color.teal_200));
        tabReportsBtn.setTextColor(tabIdx == 2 ? getResources().getColor(R.color.white) : getResources().getColor(R.color.teal_200));

        if (tabIdx == 2) {
            reportsFragment.updateReports();
        }
    }

    private void populateDemoCircuit() {
        // Create an elegant demo circuit: Crusher -> Screen -> Mill -> Cyclone (Recycle back to Mill)
        CrusherModel crusher = new CrusherModel("Crusher_01");
        ScreenModel screen = new ScreenModel("Screen_01");
        MillModel mill = new MillModel("Mill_01");
        CycloneModel cyclone = new CycloneModel("Cyclone_01");

        flowsheetView.addUnitWithPosition(crusher);
        flowsheetView.addUnitWithPosition(screen);
        flowsheetView.addUnitWithPosition(mill);
        flowsheetView.addUnitWithPosition(cyclone);

        // Add connecting streams
        // Stream 1: Crusher to Screen
        Stream s1 = new Stream("S_1");
        s1.setSourceUnitId("Crusher_01");
        s1.setDestUnitId("Screen_01");
        flowsheet.addStream(s1);

        // Stream 2: Screen undersize to Mill
        Stream s2 = new Stream("S_2");
        s2.setSourceUnitId("Screen_01");
        s2.setDestUnitId("Mill_01");
        flowsheet.addStream(s2);

        // Stream 3: Mill to Cyclone
        Stream s3 = new Stream("S_3");
        s3.setSourceUnitId("Mill_01");
        s3.setDestUnitId("Cyclone_01");
        flowsheet.addStream(s3);

        // Stream 4: Cyclone underflow (Recycle) back to Mill
        Stream s4 = new Stream("S_4");
        s4.setSourceUnitId("Cyclone_01");
        s4.setDestUnitId("Mill_01");
        flowsheet.addStream(s4);

        flowsheetView.setFlowsheet(flowsheet);
    }

    private void showAddUnitDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(getString(R.string.dialog_title_add_unit));

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 16, 32, 16);

        final Spinner spinner = new Spinner(this);
        String[] types = {
            "CONV", "CSCR", "DMCY", "ELUT", "WICY", "MILL", "FLTN",
            "EMJC", "GYRA", "CRSH", "SAGM", "HPGR", "SPIR", "SJIG"
        };
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, types);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        layout.addView(spinner);

        final EditText etName = new EditText(this);
        etName.setHint(getString(R.string.enter_unit_name));
        layout.addView(etName);

        builder.setView(layout);

        builder.setPositiveButton(getString(R.string.btn_save), (dialog, which) -> {
            String name = etName.getText().toString().trim();
            String type = spinner.getSelectedItem().toString();
            if (name.isEmpty()) {
                name = type + "_" + (flowsheet.getUnits().size() + 1);
            }

            UnitModel unit;
            switch (type) {
                case "CONV": unit = new ConveyorModel(name); break;
                case "CSCR": unit = new ScreenModel(name); break;
                case "DMCY": unit = new DenseMediumCyclone(name); break;
                case "ELUT": unit = new ElutriatorModel(name); break;
                case "WICY": unit = new CycloneModel(name); break;
                case "MILL": unit = new MillModel(name); break;
                case "FLTN": unit = new FlotationModel(name); break;
                case "EMJC": unit = new CrusherModel(name); break;
                case "GYRA": unit = new GyratoryCrusherModel(name); break;
                case "CRSH": unit = new ConeCrusherModel(name); break;
                case "SAGM": unit = new AutogenousMillModel(name); break;
                case "HPGR": unit = new HighPressureGrindingRoll(name); break;
                case "SPIR": unit = new SpiralModel(name); break;
                case "SJIG": unit = new JigModel(name); break;
                default: unit = new ConveyorModel(name); break;
            }

            flowsheetView.addUnitWithPosition(unit);
        });

        builder.setNegativeButton(getString(R.string.btn_cancel), null);
        builder.show();
    }

    private void showAddStreamDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(getString(R.string.dialog_title_stream_config));

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 16, 32, 16);

        // Source selection
        final Spinner spinnerSrc = new Spinner(this);
        String[] unitIds = flowsheet.getUnits().keySet().toArray(new String[0]);
        ArrayAdapter<String> adapterSrc = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, unitIds);
        spinnerSrc.setAdapter(adapterSrc);
        layout.addView(spinnerSrc);

        // Dest selection
        final Spinner spinnerDst = new Spinner(this);
        spinnerDst.setAdapter(adapterSrc);
        layout.addView(spinnerDst);

        builder.setView(layout);

        builder.setPositiveButton(getString(R.string.btn_save), (dialog, which) -> {
            if (unitIds.length < 2) return;
            String src = spinnerSrc.getSelectedItem().toString();
            String dst = spinnerDst.getSelectedItem().toString();

            if (!src.equals(dst)) {
                String streamId = "S_" + (flowsheet.getStreams().size() + 1);
                Stream stream = new Stream(streamId);
                stream.setSourceUnitId(src);
                stream.setDestUnitId(dst);
                flowsheet.addStream(stream);
                flowsheetView.invalidate();
            }
        });

        builder.setNegativeButton(getString(R.string.btn_cancel), null);
        builder.show();
    }

    private void runSimulation() {
        // Sync feed properties from inputs
        try {
            double solidRate = Double.parseDouble(etFeedSolidRate.getText().toString().trim());
            double waterRate = Double.parseDouble(etFeedWaterRate.getText().toString().trim());
            double density = Double.parseDouble(etFeedSolidDensity.getText().toString().trim());

            Stream feed = flowsheet.getFeedStream();
            feed.setSolidFlowRate(solidRate);
            feed.setWaterFlowRate(waterRate);
            feed.setSolidDensity(density);

            boolean success = FlowsheetSolver.solve(flowsheet);
            if (success) {
                Toast.makeText(this, getString(R.string.msg_sim_success), Toast.LENGTH_LONG).show();
                // Switch to Reports tab
                switchTab(2);
            } else {
                Toast.makeText(this, getString(R.string.msg_sim_failed), Toast.LENGTH_LONG).show();
            }
        } catch (NumberFormatException e) {
            Toast.makeText(this, getString(R.string.msg_invalid_params), Toast.LENGTH_SHORT).show();
        }
    }

    private void showEditFeedPsdDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(getString(R.string.feed_psd_title));

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 16, 32, 16);

        double[] sizes = Stream.SIZE_CLASSES;
        final double[] currentPsd = flowsheet.getFeedStream().getPsd();
        final EditText[] edits = new EditText[Stream.NUM_SIZE_CLASSES];

        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            TextView label = new TextView(this);
            label.setText(sizes[i] + " mm (% Passing):");
            layout.addView(label);

            EditText et = new EditText(this);
            et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
            et.setText(String.valueOf(currentPsd[i]));
            layout.addView(et);
            edits[i] = et;
        }

        ScrollView scrollView = new ScrollView(this);
        scrollView.addView(layout);
        builder.setView(scrollView);

        builder.setPositiveButton(getString(R.string.btn_save), (dialog, which) -> {
            try {
                double[] newPsd = new double[Stream.NUM_SIZE_CLASSES];
                for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
                    newPsd[i] = Double.parseDouble(edits[i].getText().toString().trim());
                }
                flowsheet.getFeedStream().setPsd(newPsd);
                Toast.makeText(this, "توزیع دانه‌بندی خوراک به روز شد", Toast.LENGTH_SHORT).show();
            } catch (NumberFormatException e) {
                Toast.makeText(this, getString(R.string.msg_invalid_params), Toast.LENGTH_SHORT).show();
            }
        });

        builder.setNegativeButton(getString(R.string.btn_cancel), null);
        builder.show();
    }

    @Override
    public void onNodeSelected(UnitModel unit) {
        // Open parameters config dialog
        UnitConfigDialog dialog = new UnitConfigDialog(this, unit, this);
        dialog.show();
    }

    @Override
    public void onCanvasSelected() {
        // No node selected
    }

    @Override
    public void onParamsSaved(UnitModel unit, double[] newParams) {
        unit.setParameters(newParams);
        Toast.makeText(this, "پارامترهای واحد " + unit.getId() + " با موفقیت ذخیره شدند", Toast.LENGTH_SHORT).show();
    }
}
