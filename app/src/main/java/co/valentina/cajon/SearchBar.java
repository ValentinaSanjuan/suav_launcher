package co.valentina.cajon;

import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;

import java.util.function.Consumer;

/** Barra para buscar apps por nombre. */
final class SearchBar extends LinearLayout {
    private final ImageView icon;
    private final EditText input;
    private final ImageView clear;

    /** @param onEnter se llama al pulsar la tecla de buscar del teclado */
    SearchBar(Context context, Consumer<String> onChange, Runnable onEnter) {
        super(context);
        setGravity(Gravity.CENTER_VERTICAL);
        setClipToOutline(true);

        icon = new ImageView(context);
        icon.setImageResource(R.drawable.ic_search);
        icon.setScaleType(ImageView.ScaleType.CENTER);
        addView(icon, new LayoutParams(dp(46), LayoutParams.MATCH_PARENT));

        input = new EditText(context);
        input.setBackground(null);
        input.setPadding(0, 0, 0, 0);
        input.setHint("Buscar apps");
        input.setTextSize(15);
        input.setTypeface(Style.REGULAR);
        input.setGravity(Gravity.CENTER_VERTICAL);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        addView(input, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1));

        clear = new ImageView(context);
        clear.setImageResource(R.drawable.ic_close);
        clear.setScaleType(ImageView.ScaleType.CENTER);
        clear.setContentDescription("Borrar búsqueda");
        clear.setVisibility(INVISIBLE);
        clear.setOnClickListener(v -> input.setText(""));
        addView(clear, new LayoutParams(dp(46), LayoutParams.MATCH_PARENT));

        icon.setOnClickListener(v -> {
            input.requestFocus();
            keyboard().showSoftInput(input, 0);
        });
        icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        input.setOnEditorActionListener((v, action, event) -> {
            onEnter.run();
            return true;
        });
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable text) {
                clear.setVisibility(text.length() == 0 ? INVISIBLE : VISIBLE);
                onChange.accept(text.toString().trim());
            }
        });
    }

    /** El texto y los iconos acompañan el alto de la barra. */
    void setHeightDp(int height) {
        input.setTextSize(15 + (height - 46) * 0.12f);
        float scale = 1 + (height - 46) * 0.012f;
        icon.setScaleX(scale);
        icon.setScaleY(scale);
        clear.setScaleX(scale);
        clear.setScaleY(scale);
    }

    void applyStyle(Style style, ContentFrame content) {
        setBackground(new GlassDrawable(this, content, style));
        icon.setColorFilter(style.ink(0.85f));
        clear.setColorFilter(style.ink(0.7f));
        clear.setBackground(style.ripple(0, 0));
        input.setTextColor(style.ink(1f));
        input.setHintTextColor(style.ink(0.68f));
    }

    /** Borra el texto y guarda el teclado. */
    void reset() {
        if (input.length() > 0) input.setText("");
        hideKeyboard();
    }

    void hideKeyboard() {
        if (!input.hasFocus()) return;
        keyboard().hideSoftInputFromWindow(input.getWindowToken(), 0);
        input.clearFocus();
    }

    private InputMethodManager keyboard() {
        return (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
    }

    private int dp(float v) {
        return Style.dp(getContext(), v);
    }
}
