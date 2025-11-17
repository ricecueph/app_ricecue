package com.example.ricecue;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class UserManualPagerAdapter extends RecyclerView.Adapter<UserManualPagerAdapter.PageVH> {
    private final List<Integer> imageResIds;

    public UserManualPagerAdapter(List<Integer> imageResIds) {
        this.imageResIds = imageResIds;
    }

    @NonNull
    @Override
    public PageVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_manual_page, parent, false);
        return new PageVH(view);
    }

    @Override
    public void onBindViewHolder(@NonNull PageVH holder, int position) {
        holder.imageView.setImageResource(imageResIds.get(position));
    }

    @Override
    public int getItemCount() {
        return imageResIds == null ? 0 : imageResIds.size();
    }

    static class PageVH extends RecyclerView.ViewHolder {
        ImageView imageView;
        public PageVH(@NonNull View itemView) {
            super(itemView);
            imageView = itemView.findViewById(R.id.manualImage);
        }
    }
}
