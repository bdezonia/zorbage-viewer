/*
 * zorbage-viewer: utility app for loading and viewing various image data formats
 *
 * Copyright (c) 2020-2026 Barry DeZonia All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without modification,
 * are permitted provided that the following conditions are met:
 *
 * Redistributions of source code must retain the above copyright notice, this list
 * of conditions and the following disclaimer.
 *
 * Redistributions in binary form must reproduce the above copyright notice, this
 * list of conditions and the following disclaimer in the documentation and/or other
 * materials provided with the distribution.
 *
 * Neither the name of the <copyright holder> nor the names of its contributors may
 * be used to endorse or promote products derived from this software without specific
 * prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED.
 * IN NO EVENT SHALL <COPYRIGHT HOLDER> BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
 * SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO,
 * PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR
 * BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN
 * ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH
 * DAMAGE.
 */
package nom.bdezonia.zorbage.viewer;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.function.BiConsumer;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.JTextField;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

// The fields hold the exact values. Slider positions are only an approximation.
final class DisplayRangePanel extends JPanel {

	private static final long serialVersionUID = 1L;
	private static final int STEPS = 1000;

	final JTextField minField = new JTextField(32);
	final JTextField maxField = new JTextField(32);
	final JSlider minSlider = new JSlider(0, STEPS);
	final JSlider maxSlider = new JSlider(0, STEPS);
	final JButton reset = new JButton("Reset");
	final JButton ok = new JButton("OK");
	final JButton cancel = new JButton("Cancel");
	private final JLabel status = new JLabel(" ");
	final JCheckBox live = new JCheckBox("Preview", true);
	private final BigDecimal min, max, originalMin, originalMax;
	private final BiConsumer<BigDecimal, BigDecimal> display;
	private final Timer timer = new Timer(180, e -> preview());
	private BigDecimal low, high, shownMin, shownMax;
	private boolean updating;

	DisplayRangePanel(BigDecimal min, BigDecimal max, BigDecimal originalMin, BigDecimal originalMax,
			BiConsumer<BigDecimal, BigDecimal> display) {
		super(new BorderLayout());
		this.min = min;
		this.max = max;
		this.originalMin = shownMin = originalMin;
		this.originalMax = shownMax = originalMax;
		this.display = display;
		timer.setRepeats(false);

		JPanel inputs = new JPanel(new GridLayout(0, 1));
		addBound(inputs, "Min displayable value", minField, minSlider, originalMin);
		addBound(inputs, "Max displayable value", maxField, maxSlider, originalMax);
		inputs.add(status);
		add(inputs, BorderLayout.CENTER);

		JPanel buttons = new JPanel();
		buttons.add(live);
		buttons.add(reset);
		buttons.add(ok);
		buttons.add(cancel);
		add(buttons, BorderLayout.SOUTH);
		reset.addActionListener(e -> {
			minField.setText(min.toString());
			maxField.setText(max.toString());
		});
		live.addActionListener(e -> {
			timer.stop();
			if (live.isSelected())
				preview();
			else
				showRange(originalMin, originalMax);
		});
		changed();
	}

	private void addBound(JPanel inputs, String title, JTextField field, JSlider slider, BigDecimal value) {
		JLabel label = new JLabel(title);
		label.setLabelFor(field);
		inputs.add(label);
		inputs.add(field);
		inputs.add(slider);
		field.setText(value.toString());
		field.getDocument().addDocumentListener(new DocumentListener() {
			public void insertUpdate(DocumentEvent event) { changed(); }
			public void removeUpdate(DocumentEvent event) { changed(); }
			public void changedUpdate(DocumentEvent event) { changed(); }
		});

		slider.setEnabled(min.compareTo(max) < 0);
		slider.getAccessibleContext().setAccessibleName(title);
		slider.addChangeListener(new ChangeListener() {
			private int lastPosition = slider.getValue();

			@Override
			public void stateChanged(ChangeEvent event) {
				// Pressing or releasing the thumb also fires a change event.
				// Only an actual move should replace a precisely typed value.
				if (lastPosition == slider.getValue())
					return;
				lastPosition = slider.getValue();
				if (!updating)
					applyPosition(field, lastPosition);
			}
		});
	}

	private void applyPosition(JTextField field, int position) {
		BigDecimal fraction = BigDecimal.valueOf(position).divide(BigDecimal.valueOf(STEPS));
		BigDecimal selected = min.add(max.subtract(min).multiply(fraction));
		// Ignore the temporary empty value generated by setText.
		updating = true;
		try {
			field.setText(selected.stripTrailingZeros().toString());
		}
		finally {
			updating = false;
		}
		changed();
	}

	private int position(BigDecimal value) {
		if (value.compareTo(min) <= 0)
			return 0;
		if (value.compareTo(max) >= 0)
			return STEPS;
		return value.subtract(min).multiply(BigDecimal.valueOf(STEPS))
				.divide(max.subtract(min), 0, RoundingMode.HALF_UP).intValueExact();
	}

	private BigDecimal read(JTextField field, BigDecimal fallback) {
		String text = field.getText().trim();
		return text.isEmpty() ? fallback : new BigDecimal(text);
	}

	private void changed() {
		if (updating)
			return;
		// Do not let a programmatic slider move write a rounded value back to the document.
		timer.stop();
		ok.setEnabled(false);
		updating = true;
		try {
			low = read(minField, min);
			high = read(maxField, max);
			int order = low.compareTo(high);
			if (order > 0 || (order == 0 && min.compareTo(max) != 0)) {
				status.setText("Minimum must be less than maximum.");
				return;
			}
			if (low.compareTo(min) < 0 || high.compareTo(max) > 0) {
				status.setText("Values must be within the current range.");
				return;
			}

			minSlider.setValue(position(low));
			maxSlider.setValue(position(high));
			status.setText(" ");
			ok.setEnabled(true);
			// A full image redraw is expensive. Coalesce edits and drag events.
			if (live.isSelected())
				timer.restart();
		}
		catch (NumberFormatException | ArithmeticException e) {
			status.setText("Enter two valid numbers.");
		}
		finally {
			updating = false;
		}
	}

	private void showRange(BigDecimal lower, BigDecimal upper) {
		if (lower.compareTo(shownMin) == 0 && upper.compareTo(shownMax) == 0)
			return;
		shownMin = lower;
		shownMax = upper;
		display.accept(lower, upper);
	}

	void preview() {
		if (ok.isEnabled())
			showRange(low, high);
	}

	void finish(boolean accepted) {
		timer.stop();
		if (accepted)
			preview();
		else
			showRange(originalMin, originalMax);
	}
}
