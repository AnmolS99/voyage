// Ported to PostcardMotion.swift and PostcardMotion.kt; shared/fixtures/postcard_motion.json pins all three.
/** Lengths are in card widths, angles in radians, time in seconds. x points right, y down, z at the viewer. */
export const POSTCARD_TUNING = {
  aspect: 1.25,
  leanAngle: 0.14,
  tiltFrequency: 10,
  tiltDamping: 0.7,
  pressForce: 3,
  hoverAngle: 0.018,
  hoverHeight: 0.012,
};
type PostcardTuning = typeof POSTCARD_TUNING;

/** Reduced motion: the card stays still. */
const CALM_TUNING: PostcardTuning = {
  ...POSTCARD_TUNING, leanAngle: 0, pressForce: 0, hoverAngle: 0, hoverHeight: 0,
};

const MAX_STEP = 1 / 240;
const MAX_FRAME = 1 / 15;

export type PostcardPose = { z: number; pitch: number; yaw: number };
type Point = { x: number; y: number };

const atRest = (): PostcardPose => ({ z: 0, pitch: 0, yaw: 0 });
const clamp = (value: number, limit: number) => Math.max(-limit, Math.min(limit, value));
const spring = (offset: number, velocity: number, frequency: number, damping: number) =>
  frequency * frequency * offset - 2 * damping * frequency * velocity;

/** A stiff card on springs. Touch, mouse and phone tilt only add forces, so any of them can take over mid-swing. */
export class PostcardMotion {
  readonly pose = atRest();
  private readonly velocity = atRest();
  private leaning: Point = { x: 0, y: 0 };
  private pressed: Point | null = null;
  private time = 0;
  private readonly tuning: PostcardTuning;

  constructor(calm = false) {
    this.tuning = calm ? CALM_TUNING : POSTCARD_TUNING;
  }

  /** Turns the face toward a direction, from -1 to 1 on each axis. */
  lean(x: number, y: number) {
    this.leaning = { x: clamp(x, 1), y: clamp(y, 1) };
  }

  /** Dips the card at a point measured from its centre. */
  press(x: number, y: number) {
    this.pressed = { x, y };
  }

  release() {
    this.pressed = null;
  }

  advance(seconds: number) {
    const frame = Math.min(seconds, MAX_FRAME);
    const steps = Math.ceil(frame / MAX_STEP);
    for (let i = 0; i < steps; i++) this.step(frame / steps);
  }

  private step(dt: number) {
    const { pose, velocity, tuning, leaning, pressed } = this;
    this.time += dt;

    const drift = tuning.hoverAngle;
    const yaw = leaning.x * tuning.leanAngle + drift * Math.sin(this.time * 0.9);
    const pitch = -leaning.y * tuning.leanAngle + drift * Math.sin(this.time * 1.3 + 1);
    const height = tuning.hoverHeight * Math.sin(this.time * 1.1);

    const { aspect, tiltFrequency, tiltDamping } = tuning;
    const press = pressed ? tuning.pressForce : 0;
    const arm = pressed ?? { x: 0, y: 0 };

    const acceleration = {
      z: spring(height - pose.z, velocity.z, tiltFrequency, 0.7) - press,
      pitch: spring(pitch - pose.pitch, velocity.pitch, tiltFrequency, tiltDamping) - (press * arm.y * 12) / (aspect * aspect),
      yaw: spring(yaw - pose.yaw, velocity.yaw, tiltFrequency, tiltDamping) + press * arm.x * 12,
    };
    for (const axis of ["z", "pitch", "yaw"] as const) {
      velocity[axis] += acceleration[axis] * dt;
      pose[axis] += velocity[axis] * dt;
    }
  }
}

/** Matte paper lit from the upper right, with its shadows on the page below. Opacities are of the shadow at rest. */
export function postcardLight({ z, pitch, yaw }: PostcardPose) {
  const height = Math.max(0, z);
  const facing = yaw * 0.6 + pitch * 0.8;
  const shadow = (offset: number, spread: number, opacity: number) => ({
    x: -offset * 0.6, y: offset,
    scaleX: Math.cos(yaw) * spread, scaleY: Math.cos(pitch) * spread,
    opacity,
  });
  return {
    contact: shadow(0.012 + height * 0.2, 1, Math.max(0, 1 - height * 8)),
    cast: shadow(0.045 + height * 0.7, 1 + height * 0.3, 1),
    sheen: { x: 0.264 + yaw * 2.64, y: -0.33 - pitch * 3.3, opacity: Math.max(0, 0.1 + facing * 0.5) },
    shade: Math.max(0, -facing * 0.3),
  };
}
