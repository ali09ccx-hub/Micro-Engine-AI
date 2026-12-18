/**
 * micro engine - Spatial 3D & Multi-Genre WebAudio Manager
 */
(function(global) {
  'use strict';

  function createAudioManager() {
    var audioCtx = null;
    var droneNodes = null;
    var activeClips = new Map();

    function ensureAudio() {
      if (!audioCtx) {
        var AC = window.AudioContext || window.webkitAudioContext;
        if (AC) audioCtx = new AC();
      }
      if (audioCtx && audioCtx.state === 'suspended') {
        audioCtx.resume().catch(function() {});
      }
      return audioCtx;
    }

    function startAmbient(stylePreset) {
      if (stylePreset !== 'PS1_HORROR') {
        stopAmbient();
        return;
      }
      var ctx = ensureAudio();
      if (!ctx || droneNodes) return;
      try {
        var osc1 = ctx.createOscillator(), osc2 = ctx.createOscillator();
        var filter = ctx.createBiquadFilter(), gain = ctx.createGain();
        osc1.type = 'sawtooth'; osc1.frequency.value = 46;
        osc2.type = 'triangle'; osc2.frequency.value = 48.5;
        filter.type = 'lowpass'; filter.frequency.value = 180;
        gain.gain.value = 0.035;
        osc1.connect(filter); osc2.connect(filter); filter.connect(gain); gain.connect(ctx.destination);
        osc1.start(); osc2.start();
        droneNodes = { osc1: osc1, osc2: osc2 };
      } catch (e) {}
    }

    function stopAmbient() {
      if (!droneNodes) return;
      try { droneNodes.osc1.stop(); droneNodes.osc2.stop(); } catch (e) {}
      droneNodes = null;
    }

    function playSpatialSfx(kind, pos) {
      var ctx = ensureAudio();
      if (!ctx) return;
      try {
        var osc = ctx.createOscillator();
        var gain = ctx.createGain();
        var dest = ctx.destination;

        if (pos && ctx.createPanner) {
          var panner = ctx.createPanner();
          panner.panningModel = 'HRTF';
          panner.distanceModel = 'inverse';
          panner.positionX.value = pos.x || 0;
          panner.positionY.value = pos.y || 0;
          panner.positionZ.value = pos.z || 0;
          panner.connect(dest);
          dest = panner;
        }

        var t = ctx.currentTime;
        if (kind === 'jump') {
          osc.type = 'sine';
          osc.frequency.setValueAtTime(220, t);
          osc.frequency.exponentialRampToValueAtTime(480, t + 0.14);
          gain.gain.setValueAtTime(0.09, t);
          gain.gain.exponentialRampToValueAtTime(0.001, t + 0.16);
          osc.connect(gain); gain.connect(dest);
          osc.start(); osc.stop(t + 0.17);
        } else if (kind === 'collect') {
          osc.type = 'triangle';
          osc.frequency.setValueAtTime(587, t);
          osc.frequency.setValueAtTime(880, t + 0.08);
          gain.gain.setValueAtTime(0.11, t);
          gain.gain.exponentialRampToValueAtTime(0.001, t + 0.25);
          osc.connect(gain); gain.connect(dest);
          osc.start(); osc.stop(t + 0.26);
        } else if (kind === 'scare') {
          osc.type = 'sawtooth';
          osc.frequency.setValueAtTime(380, t);
          osc.frequency.exponentialRampToValueAtTime(68, t + 0.55);
          gain.gain.setValueAtTime(0.24, t);
          gain.gain.exponentialRampToValueAtTime(0.001, t + 0.6);
          osc.connect(gain); gain.connect(dest);
          osc.start(); osc.stop(t + 0.62);
        } else {
          osc.type = 'square';
          osc.frequency.setValueAtTime(620, t);
          gain.gain.setValueAtTime(0.05, t);
          gain.gain.exponentialRampToValueAtTime(0.001, t + 0.06);
          osc.connect(gain); gain.connect(dest);
          osc.start(); osc.stop(t + 0.07);
        }
      } catch (e) {}
    }

    function playMediaUrl(url, volume, loop) {
      if (!url) return;
      try {
        var audio = activeClips.get(url);
        if (!audio) {
          audio = new Audio(url);
          activeClips.set(url, audio);
        }
        audio.volume = typeof volume === 'number' ? Math.max(0, Math.min(1, volume)) : 0.7;
        audio.loop = !!loop;
        audio.currentTime = 0;
        audio.play().catch(function() {});
      } catch (e) {}
    }

    function stopAllMedia() {
      stopAmbient();
      activeClips.forEach(function(a) {
        try { a.pause(); a.currentTime = 0; } catch (e) {}
      });
    }

    return {
      ensureAudio: ensureAudio,
      startAmbient: startAmbient,
      stopAmbient: stopAmbient,
      playSpatialSfx: playSpatialSfx,
      playMediaUrl: playMediaUrl,
      stopAllMedia: stopAllMedia
    };
  }

  global.MicroAudio = {
    create: createAudioManager
  };
})(window);
