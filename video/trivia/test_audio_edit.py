import unittest

import numpy as np

from kit.audio_edit import RATE, at_frame, cue, duck_music


class SoundTest(unittest.TestCase):
    def test_contact_and_overlapping_decay(self):
        bus = np.zeros((RATE, 2))
        hit = np.ones(3200)
        cue(bus, hit, 9 / 30, fade_in=0, fade_out=0.01)
        self.assertEqual(np.flatnonzero(bus[:, 0])[0], at_frame(9))
        cue(bus, hit, 10 / 30, fade_in=0, fade_out=0.01)
        np.testing.assert_array_equal(bus[at_frame(10)], [2, 2])
        self.assertEqual(bus[at_frame(12) - 1, 0], 0)
        np.testing.assert_array_equal(hit, np.ones(3200))

    def test_ducking_recovers_and_keeps_exact_frame_count(self):
        music = np.ones((at_frame(91), 2))
        voice = np.zeros(len(music))
        voice[RATE:2 * RATE] = 0.1
        out = duck_music(music, voice)
        self.assertEqual(out.shape, music.shape)
        np.testing.assert_allclose(out[[0, -1]], 1)
        np.testing.assert_allclose(out[RATE * 3 // 2], 0.74)
        self.assertTrue(0.74 < out[RATE, 0] < 1)
        np.testing.assert_allclose(duck_music(music, np.column_stack((voice, voice))), out)

    def test_rejects_misaligned_buses(self):
        with self.assertRaises(ValueError):
            duck_music(np.zeros((1600, 2)), np.zeros(1599))
