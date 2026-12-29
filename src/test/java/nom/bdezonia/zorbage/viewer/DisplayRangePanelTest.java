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

import static org.junit.Assert.*;

import java.math.BigDecimal;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.SwingUtilities;

import org.junit.Test;

public class DisplayRangePanelTest {

	@Test
	public void sliderCoversHugeSignedRangeAndReachesBothEndpoints() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			BigDecimal low = new BigDecimal("-2E+500");
			BigDecimal high = new BigDecimal("6E+500");
			DisplayRangePanel panel = new DisplayRangePanel(low, high, low, high, (a, b) -> {});

			panel.minSlider.setValue(panel.minSlider.getMaximum() / 4);
			assertEquals(0, new BigDecimal(panel.minField.getText()).signum());
			panel.minSlider.setValue(0);
			assertEquals(0, low.compareTo(new BigDecimal(panel.minField.getText())));
			panel.maxSlider.setValue(panel.maxSlider.getMaximum() / 2);
			assertEquals(0, new BigDecimal("2E+500").compareTo(new BigDecimal(panel.maxField.getText())));
			panel.maxSlider.setValue(panel.maxSlider.getMaximum());
			assertEquals(0, high.compareTo(new BigDecimal(panel.maxField.getText())));
			panel.finish(false);
		});
	}

	@Test
	public void typedValuesSurviveSliderSynchronizationAndImmediateConfirmation() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			AtomicReference<BigDecimal> min = new AtomicReference<>();
			DisplayRangePanel panel = new DisplayRangePanel(BigDecimal.ZERO, BigDecimal.TEN,
					BigDecimal.ZERO, BigDecimal.TEN, (a, b) -> min.set(a));

			String exact = "3.123456789012345678901234567890";
			panel.minField.setText(exact);
			assertTrue(panel.minSlider.getValue() > 0);
			panel.minSlider.setValueIsAdjusting(true);
			panel.minSlider.setValueIsAdjusting(false);
			assertEquals(exact, panel.minField.getText());
			panel.maxSlider.setValue(panel.maxSlider.getMaximum() / 2);
			assertEquals(exact, panel.minField.getText());
			panel.finish(true);
			assertEquals(new BigDecimal(exact), min.get());
		});
	}

	@Test
	public void invalidEditsDoNotApplyAndCancelRestoresTheOriginalRange() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			AtomicReference<BigDecimal> min = new AtomicReference<>();
			AtomicReference<BigDecimal> max = new AtomicReference<>();
			DisplayRangePanel panel = new DisplayRangePanel(BigDecimal.ZERO, BigDecimal.TEN,
					BigDecimal.ONE, BigDecimal.valueOf(8), (a, b) -> { min.set(a); max.set(b); });

			for (String invalid : new String[] {"1e-", "NaN", "9", "-1"}) {
				panel.minField.setText(invalid);
				assertFalse(panel.ok.isEnabled());
			}
			assertNull(min.get());
			panel.reset.doClick(0);
			assertTrue(panel.ok.isEnabled());
			panel.preview();
			assertEquals(BigDecimal.ZERO, min.get());
			assertEquals(BigDecimal.TEN, max.get());
			panel.finish(false);
			assertEquals(BigDecimal.ONE, min.get());
			assertEquals(BigDecimal.valueOf(8), max.get());
		});
	}

	@Test
	public void previewUsesLatestEditAndCanBeDisabledBeforeConfirming() throws Exception {
		CountDownLatch previewed = new CountDownLatch(1);
		AtomicReference<BigDecimal> shown = new AtomicReference<>();
		AtomicReference<DisplayRangePanel> created = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> {
			DisplayRangePanel panel = new DisplayRangePanel(BigDecimal.ZERO, BigDecimal.TEN,
					BigDecimal.ZERO, BigDecimal.TEN, (a, b) -> {
						shown.set(a);
						previewed.countDown();
					});
			created.set(panel);
			panel.minField.setText("1");
			panel.minField.setText("2");
		});

		assertTrue(previewed.await(5, TimeUnit.SECONDS));
		SwingUtilities.invokeAndWait(() -> {
			DisplayRangePanel panel = created.get();
			assertEquals(BigDecimal.valueOf(2), shown.get());
			panel.live.doClick(0);
			assertEquals(BigDecimal.ZERO, shown.get());
			panel.finish(true);
			assertEquals(BigDecimal.valueOf(2), shown.get());
		});
	}

	@Test
	public void constantImagesDoNotDivideByZero() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			BigDecimal value = new BigDecimal("4.5E-300");
			DisplayRangePanel panel = new DisplayRangePanel(value, value, value, value, (a, b) -> {});
			assertFalse(panel.minSlider.isEnabled());
			assertFalse(panel.maxSlider.isEnabled());
			assertTrue(panel.ok.isEnabled());
			panel.finish(true);
		});
	}
}
