package com.fvision.camera.export;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import com.fvision.camera.view.customview.MyDialog;

/** Shared transfer, confirmation and completion UI. */
public final class CameraPanel extends Dialog {
    final Button primary, cancel, delete;
    final TextView info, percent, detail;
    final ProgressBar track;

    public CameraPanel(Context ctx,String title,String message) {
        super(ctx,0x7f0b000a);
        setContentView(0x7f070017);
        ((TextView)findViewById(0x7f06005f)).setText(title);
        info = (TextView)findViewById(0x7f06000f);
        info.setText(message);
        detail = (TextView)findViewById(android.R.id.text2);
        percent = (TextView)findViewById(android.R.id.text1);
        track = (ProgressBar)findViewById(android.R.id.progress);
        primary = (Button)findViewById(0x7f060068);
        delete = (Button)findViewById(0x7f060048);
        cancel = (Button)findViewById(0x7f06000a);
        primary.setVisibility(View.GONE);
        delete.setVisibility(View.GONE);
        cancel.setOnClickListener(v -> dismiss());
    }

    void progress(int value,String line) {
        track.setVisibility(View.VISIBLE);
        track.setProgress(value);
        percent.setVisibility(View.VISIBLE);
        percent.setText(value+"%");
        detail.setVisibility(View.VISIBLE);
        detail.setText(line);
    }

    public static void confirmDelete(View view, MyDialog.OnFloatWindonsClickLinteners listener) {
        TextView name = (TextView)view.getRootView().findViewById(0x7f06000f);
        if (name == null || name.length()==0) return;
        CameraPanel panel = new CameraPanel(view.getContext(),"Delete " + name.getText() + "?",
                "This permanently deletes the selected file.");
        panel.delete.setVisibility(View.VISIBLE);
        panel.delete.setOnClickListener(v -> {
            v.setEnabled(false);
            panel.dismiss();
            listener.onOk(view);
        });
        panel.show();
    }

    public static void links(View root) {
        String profile = "https://github.com/HamzaETTH";
        root.findViewById(0x7f06006b).setOnClickListener(v -> openLink(v,profile));
        root.findViewById(0x7f06006c).setOnClickListener(v ->
                openLink(v,profile+"/Enhanced-Head-Unit-Dashcam/releases/latest"));
    }

    private static void openLink(View view,String url) {
        try {
            view.getContext().startActivity(new android.content.Intent(
                    android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (android.content.ActivityNotFoundException | SecurityException ex) {
            android.widget.Toast.makeText(view.getContext(),"Open in a browser: "+url,
                    android.widget.Toast.LENGTH_LONG).show();
        }
    }

    public static void setup(Dialog dialog, Context context) {
        if (!(context instanceof Activity)) return;
        Activity activity = (Activity)context;
        View privacy = dialog.findViewById(android.R.id.button3);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            privacy.setOnClickListener(v -> {
                dialog.dismiss();
                io.github.hamzaetth.insights.InsightsHost.show(activity);
            });
        } else privacy.setVisibility(View.INVISIBLE);
        View format = dialog.findViewById(0x7f060036);
        format.setOnClickListener(v -> {
            if (activity.isFinishing()) return;
            dialog.dismiss();
            // The original handler opens FormatTfDialog and waits for confirmation.
            View command = activity.findViewById(0x7f060036);
            if (command != null) command.performClick();
        });
        dialog.findViewById(0x7f060005).setOnClickListener(v -> dialog.dismiss());
    }
}
