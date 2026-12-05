package gps.satfix;

import android.content.Context;
import android.widget.ArrayAdapter;
import android.widget.Filter;

import java.util.ArrayList;
import java.util.List;

/** Adapter for the Material dropdown menus. It never filters, so every choice always shows. */
final class DropdownAdapter extends ArrayAdapter<String> {
    private final List<String> all;
    private final Filter noFilter = new Filter() {
        @Override
        protected FilterResults performFiltering(CharSequence constraint) {
            FilterResults results = new FilterResults();
            results.values = all;
            results.count = all.size();
            return results;
        }

        @Override
        protected void publishResults(CharSequence constraint, FilterResults results) {
            notifyDataSetChanged();
        }
    };

    DropdownAdapter(Context context, List<String> items) {
        super(context, R.layout.dropdown_item, new ArrayList<String>(items));
        all = new ArrayList<String>(items);
    }

    @Override
    public Filter getFilter() {
        return noFilter;
    }
}
