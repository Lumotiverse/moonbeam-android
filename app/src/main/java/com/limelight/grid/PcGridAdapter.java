package com.limelight.grid;

import android.content.Context;
import android.content.res.Configuration;
import android.util.DisplayMetrics;
import android.view.ViewGroup;
import android.widget.RelativeLayout;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.limelight.PcView;
import com.limelight.R;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.PairingManager;
import com.limelight.preferences.PreferenceConfiguration;

import java.util.Collections;
import java.util.Comparator;

public class PcGridAdapter extends GenericGridAdapter<PcView.ComputerObject> {

    public PcGridAdapter(Context context, PreferenceConfiguration prefs) {
        super(context, getLayoutIdForPreferences(prefs));
    }

    private static int getLayoutIdForPreferences(PreferenceConfiguration prefs) {
        return R.layout.pc_grid_item;
    }

    public void updateLayoutWithPreferences(Context context, PreferenceConfiguration prefs) {
        // This will trigger the view to reload with the new layout
        setLayoutId(getLayoutIdForPreferences(prefs));
    }

    public void addComputer(PcView.ComputerObject computer) {
        itemList.add(computer);
        sortList();
    }

    private void sortList() {
        Collections.sort(itemList, new Comparator<PcView.ComputerObject>() {
            @Override
            public int compare(PcView.ComputerObject lhs, PcView.ComputerObject rhs) {
                return lhs.details.name.toLowerCase().compareTo(rhs.details.name.toLowerCase());
            }
        });
    }

    public boolean removeComputer(PcView.ComputerObject computer) {
        return itemList.remove(computer);
    }

    // Moonbeam: in portrait, three hosts per row (see layout-port/pc_grid_view.xml)
    private static final int PORTRAIT_COLUMNS = 3;
    private static final int PORTRAIT_GRID_PADDING_DP = 16;
    private static final int PORTRAIT_TILE_PADDING_DP = 8;

    /** Scales a host tile to fill its column in portrait. Landscape keeps Moonlight's fixed sizes. */
    private void sizeTileForPortrait(View parentView, ImageView imgView, ProgressBar prgView,
                                     TextView txtView, ImageView overlayView) {
        if (context.getResources().getConfiguration().orientation != Configuration.ORIENTATION_PORTRAIT) {
            return;
        }

        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        int gridPadding = Math.round(PORTRAIT_GRID_PADDING_DP * metrics.density);
        int tilePadding = Math.round(PORTRAIT_TILE_PADDING_DP * metrics.density);
        int column = (metrics.widthPixels - 2 * gridPadding) / PORTRAIT_COLUMNS;
        int image = column - 2 * tilePadding;

        parentView.setPadding(tilePadding, tilePadding, tilePadding, tilePadding);
        setSize(imgView, image, image, 0);
        // Moonlight places the status icon over the computer's screen: 50/125 of the
        // icon's size, 28/125 down from its top
        int overlay = image * 50 / 125;
        int overlayTop = image * 28 / 125;
        setSize(overlayView, overlay, overlay, overlayTop);
        setSize(prgView, overlay, overlay, overlayTop);
        ViewGroup.LayoutParams textParams = txtView.getLayoutParams();
        textParams.width = image;
        txtView.setLayoutParams(textParams);
    }

    private static void setSize(View view, int width, int height, int topMargin) {
        ViewGroup.LayoutParams params = view.getLayoutParams();
        params.width = width;
        params.height = height;
        if (params instanceof RelativeLayout.LayoutParams) {
            ((RelativeLayout.LayoutParams) params).topMargin = topMargin;
        }
        view.setLayoutParams(params);
    }

    @Override
    public void populateView(View parentView, ImageView imgView, ProgressBar prgView, TextView txtView, ImageView overlayView, PcView.ComputerObject obj) {
        sizeTileForPortrait(parentView, imgView, prgView, txtView, overlayView);

        imgView.setImageResource(R.drawable.ic_computer);
        if (obj.details.state == ComputerDetails.State.ONLINE) {
            imgView.setAlpha(1.0f);
        }
        else {
            imgView.setAlpha(0.4f);
        }

        if (obj.details.state == ComputerDetails.State.UNKNOWN) {
            prgView.setVisibility(View.VISIBLE);
        }
        else {
            prgView.setVisibility(View.INVISIBLE);
        }

        txtView.setText(obj.details.name);
        if (obj.details.state == ComputerDetails.State.ONLINE) {
            txtView.setAlpha(1.0f);
        }
        else {
            txtView.setAlpha(0.4f);
        }

        if (obj.details.state == ComputerDetails.State.OFFLINE) {
            overlayView.setImageResource(R.drawable.ic_pc_offline);
            overlayView.setAlpha(0.4f);
            overlayView.setVisibility(View.VISIBLE);
        }
        // We must check if the status is exactly online and unpaired
        // to avoid colliding with the loading spinner when status is unknown
        else if (obj.details.state == ComputerDetails.State.ONLINE &&
                obj.details.pairState == PairingManager.PairState.NOT_PAIRED) {
            overlayView.setImageResource(R.drawable.ic_lock);
            overlayView.setAlpha(1.0f);
            overlayView.setVisibility(View.VISIBLE);
        }
        else {
            overlayView.setVisibility(View.GONE);
        }
    }
}
