import { onSettled } from "solid-js";

export const TempoStep = (props: { delta: number; label: string; disabled: boolean; onStep: () => void }) => {
  let timer: number | undefined;
  let holding = false;
  let started = 0;
  let pointerId: number | undefined;
  const stop = () => {
    clearTimeout(timer);
    holding = false;
    pointerId = undefined;
  };
  const repeat = () => {
    if (!holding || props.disabled) return stop();
    props.onStep();
    timer = setTimeout(repeat, performance.now() - started >= 2_000 ? 45 : 90);
  };
  const start = () => {
    if (holding || props.disabled) return;
    holding = true;
    started = performance.now();
    props.onStep();
    timer = setTimeout(repeat, 400);
  };
  onSettled(() => {
    const onVisibilityChange = () => { if (document.hidden) stop(); };
    window.addEventListener("blur", stop);
    window.addEventListener("pagehide", stop);
    document.addEventListener("visibilitychange", onVisibilityChange);
    return () => {
      stop();
      window.removeEventListener("blur", stop);
      window.removeEventListener("pagehide", stop);
      document.removeEventListener("visibilitychange", onVisibilityChange);
    };
  });
  return (
    <button type="button" class={{ step: true, fine: Math.abs(props.delta) === 1 }}
            aria-label={props.label} disabled={props.disabled}
            onPointerDown={event => {
              if (!event.isPrimary || event.button !== 0 || holding) return;
              event.currentTarget.setPointerCapture(event.pointerId);
              start();
              pointerId = event.pointerId;
            }}
            onPointerMove={event => {
              if (event.pointerId !== pointerId) return;
              const bounds = event.currentTarget.getBoundingClientRect();
              if (event.clientX < bounds.left || event.clientX > bounds.right ||
                  event.clientY < bounds.top || event.clientY > bounds.bottom) stop();
            }}
            onPointerUp={event => { if (event.pointerId === pointerId) stop(); }}
            onPointerCancel={stop} onLostPointerCapture={stop} onBlur={stop}
            onKeyDown={event => {
              if (event.key === " " || event.key === "Enter") {
                event.preventDefault();
                if (!event.repeat) start();
              }
            }}
            onKeyUp={event => {
              if (event.key === " " || event.key === "Enter") {
                event.preventDefault();
                stop();
              }
            }}
            onClick={event => {
              // Pointer and keyboard presses are handled above; retain native
              // click activation for assistive technology without a double step.
              if (event.detail === 0 && !props.disabled) props.onStep();
            }}
            onContextMenu={event => event.preventDefault()}>
      {props.delta === -1 ? "−" : props.delta === 1 ? "+" : props.delta < 0 ? "−10" : "+10"}
    </button>
  );
};
