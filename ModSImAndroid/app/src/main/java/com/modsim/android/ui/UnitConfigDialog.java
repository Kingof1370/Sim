package com.modsim.android.ui;

import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.modsim.android.R;
import com.modsim.android.models.UnitModel;
import java.util.ArrayList;
import java.util.List;

public class UnitConfigDialog extends Dialog {

    public interface OnParamsSavedListener {
        void onParamsSaved(UnitModel unit, double[] newParams);
    }

    private UnitModel unit;
    private OnParamsSavedListener listener;
    private List<EditText> inputFields = new ArrayList<>();

    public UnitConfigDialog(Context context, UnitModel unit, OnParamsSavedListener listener) {
        super(context);
        this.unit = unit;
        this.listener = listener;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.dialog_unit_config);

        TextView tvTitle = findViewById(R.id.tv_dialog_title);
        tvTitle.setText(getContext().getString(R.string.dialog_title_unit_config) + " (" + unit.getId() + ")");

        LinearLayout container = findViewById(R.id.params_dynamic_container);
        container.removeAllViews();

        double[] params = unit.getParameters();
        String[] labels = getFarsiLabelsForUnit(unit.getType());

        for (int i = 0; i < params.length; i++) {
            // Label
            TextView tvLabel = new TextView(getContext());
            tvLabel.setText(labels[i]);
            tvLabel.setTextSize(14f);
            tvLabel.setPadding(0, 10, 0, 5);
            container.addView(tvLabel);

            // Edit Text
            EditText etValue = new EditText(getContext());
            etValue.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
            etValue.setText(String.valueOf(params[i]));
            container.addView(etValue);
            inputFields.add(etValue);
        }

        Button btnCancel = findViewById(R.id.btn_dialog_cancel);
        Button btnSave = findViewById(R.id.btn_dialog_save);

        btnCancel.setOnClickListener(v -> dismiss());

        btnSave.setOnClickListener(v -> {
            try {
                double[] newParams = new double[params.length];
                for (int i = 0; i < params.length; i++) {
                    newParams[i] = Double.parseDouble(inputFields.get(i).getText().toString().trim());
                }
                if (listener != null) {
                    listener.onParamsSaved(unit, newParams);
                }
                dismiss();
            } catch (NumberFormatException e) {
                Toast.makeText(getContext(), getContext().getString(R.string.msg_invalid_params), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private String[] getFarsiLabelsForUnit(String type) {
        switch (type) {
            case "CONV":
                return new String[]{
                    getContext().getString(R.string.param_conv_width),
                    getContext().getString(R.string.param_conv_freeboard),
                    getContext().getString(R.string.param_conv_angle),
                    getContext().getString(R.string.param_conv_speed),
                    getContext().getString(R.string.param_conv_repose),
                    getContext().getString(R.string.param_conv_density)
                };
            case "CSCR":
                return new String[]{
                    getContext().getString(R.string.param_cscr_mesh),
                    getContext().getString(R.string.param_cscr_open_area),
                    getContext().getString(R.string.param_cscr_angle),
                    getContext().getString(R.string.param_cscr_aperture),
                    getContext().getString(R.string.param_cscr_moisture),
                    getContext().getString(R.string.param_cscr_water)
                };
            case "DMCY":
                return new String[]{
                    getContext().getString(R.string.param_dmcy_med_density),
                    getContext().getString(R.string.param_dmcy_diameter),
                    getContext().getString(R.string.param_dmcy_model_type)
                };
            case "DOFI":
                return new String[]{
                    getContext().getString(R.string.param_dofi_field_strength),
                    getContext().getString(R.string.param_dofi_sat_mag),
                    getContext().getString(R.string.param_dofi_velocity),
                    getContext().getString(R.string.param_dofi_recovery)
                };
            case "DYNA":
                return new String[]{
                    getContext().getString(R.string.param_dyna_density)
                };
            case "ELUT":
                return new String[]{
                    getContext().getString(R.string.param_elut_bypass),
                    getContext().getString(R.string.param_elut_sharpness),
                    getContext().getString(R.string.param_elut_v50),
                    getContext().getString(R.string.param_elut_sphericity)
                };
            case "EMJC":
                return new String[]{
                    getContext().getString(R.string.param_emjc_gap),
                    getContext().getString(R.string.param_emjc_rmax),
                    getContext().getString(R.string.param_emjc_m),
                    getContext().getString(R.string.param_emjc_wi)
                };
            case "WICY":
                return new String[]{
                    getContext().getString(R.string.param_wicy_diameter),
                    getContext().getString(R.string.param_wicy_vortex),
                    getContext().getString(R.string.param_wicy_apex),
                    getContext().getString(R.string.param_wicy_inlet),
                    getContext().getString(R.string.param_wicy_water),
                    getContext().getString(R.string.param_wicy_water) // sharpness index duplicate
                };
            case "MILL":
                return new String[]{
                    getContext().getString(R.string.param_mill_length),
                    getContext().getString(R.string.param_mill_diameter),
                    getContext().getString(R.string.param_mill_wi),
                    getContext().getString(R.string.param_mill_speed),
                    getContext().getString(R.string.param_mill_filling)
                };
            case "FLTN":
                return new String[]{
                    getContext().getString(R.string.param_fltn_rate_const),
                    getContext().getString(R.string.param_fltn_max_rec),
                    getContext().getString(R.string.param_fltn_cells),
                    getContext().getString(R.string.param_fltn_volume)
                };
            case "GYRA":
                return new String[]{
                    getContext().getString(R.string.param_gyra_oss),
                    getContext().getString(R.string.param_gyra_pt),
                    getContext().getString(R.string.param_gyra_wi)
                };
            case "CRSH":
                return new String[]{
                    getContext().getString(R.string.param_crsh_css),
                    getContext().getString(R.string.param_crsh_kk),
                    getContext().getString(R.string.param_crsh_wi),
                    getContext().getString(R.string.param_crsh_k1),
                    getContext().getString(R.string.param_crsh_k2),
                    getContext().getString(R.string.param_crsh_type)
                };
            case "SAGM":
                return new String[]{
                    getContext().getString(R.string.param_sagm_diam),
                    getContext().getString(R.string.param_sagm_len),
                    getContext().getString(R.string.param_sagm_jball),
                    getContext().getString(R.string.param_sagm_jtotal),
                    getContext().getString(R.string.param_sagm_afactor),
                    getContext().getString(R.string.param_sagm_kattr),
                    getContext().getString(R.string.param_sagm_tau)
                };
            case "HPGR":
                return new String[]{
                    getContext().getString(R.string.param_hpgr_diam),
                    getContext().getString(R.string.param_hpgr_width),
                    getContext().getString(R.string.param_hpgr_speed),
                    getContext().getString(R.string.param_hpgr_force),
                    getContext().getString(R.string.param_hpgr_gap),
                    getContext().getString(R.string.param_hpgr_bypass)
                };
            case "SPIR":
                return new String[]{
                    getContext().getString(R.string.param_spir_outer),
                    getContext().getString(R.string.param_spir_inner),
                    getContext().getString(R.string.param_spir_num)
                };
            case "SJIG":
                return new String[]{
                    getContext().getString(R.string.param_jig_cutter),
                    getContext().getString(R.string.param_jig_strat)
                };
            default:
                return new String[]{"پارامتر ۱", "پارامتر ۲", "پارامتر ۳", "پارامتر ۴", "پارامتر ۵", "پارامتر ۶", "پارامتر ۷"};
        }
    }
}
