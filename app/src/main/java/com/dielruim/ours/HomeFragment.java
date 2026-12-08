package com.dielruim.ours;

import android.app.DatePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.dielruim.ours.databinding.FragmentHomeBinding;
import com.google.firebase.firestore.ListenerRegistration;

import java.time.LocalDate;
import java.util.List;

public class HomeFragment extends Fragment {
    private FragmentHomeBinding b;
    private ListenerRegistration reg;
    private String code = "";
    private boolean partnerJoined;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle s) {
        b = FragmentHomeBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Context app = requireContext().getApplicationContext();
        b.joinOtherBtn.setOnClickListener(v ->
                new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Ввести код партнёра?")
                        .setMessage("Твоя текущая пара останется пустой, а ты перейдёшь на экран ввода кода.")
                        .setPositiveButton("Продолжить", (d, w) -> {
                            Prefs.setCoupleId(app, null);
                            Intent i = new Intent(requireContext(), PairActivity.class);
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                            startActivity(i);
                        })
                        .setNegativeButton("Отмена", null)
                        .show());
        b.colorBtn.setOnClickListener(v -> WidgetColors.show(requireContext()));
        render(app);

        reg = Repo.couple(app).addSnapshotListener((snap, e) -> {
            if (snap == null || !snap.exists() || b == null) return;
            Long sd = snap.getLong("startDate");
            Prefs.setStartDay(app, sd == null ? -1 : sd);
            String c = snap.getString("code");
            code = c == null ? "" : c;
            Object m = snap.get("members");
            partnerJoined = m instanceof List && ((List<?>) m).size() >= 2;
            render(app);
            TogetherWidget.updateAll(app);
        });
    }

    private void render(Context app) {
        if (b == null) return;
        long sd = Prefs.getStartDay(app);
        if (sd < 0) {
            b.daysText.setText("♥");
            b.daysLabel.setText("Задай дату в меню ⋮");;
            b.ymdText.setText("");
            b.milestoneText.setText("");
        } else {
            long d = Together.days(sd);
            b.daysText.setText(Together.spaced(d));
            b.daysLabel.setText(Ui.plural(d, "день", "дня", "дней") + " вместе");
            b.ymdText.setText(Together.ymd(sd));
            Together.Milestone ms = Together.next(sd);
            if (ms == null) b.milestoneText.setText("");
            else if (ms.daysLeft == 0) b.milestoneText.setText("Сегодня: " + ms.label + " 🎉");
            else b.milestoneText.setText("Ближайшая дата: " + ms.label + " — через " + ms.daysLeft + " "
                    + Ui.plural(ms.daysLeft, "день", "дня", "дней"));
        }
        b.codeText.setText(code);
        b.partnerText.setText(partnerJoined ? "Партнёр подключён ✓" : "Партнёр ещё не подключён. Отправь ему этот код:");
        b.joinOtherBtn.setVisibility(partnerJoined ? View.GONE : View.VISIBLE);
        b.codeText.setVisibility(partnerJoined ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (b != null) render(requireContext().getApplicationContext());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (reg != null) reg.remove();
        reg = null;
        b = null;
    }
}
