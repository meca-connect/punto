//! Punto's input filter. No heap, locks, drawing API or device state.
//! Coordinates in sixteenths of a nominal pixel, nib width in eighths.
//! The 64-bit return value is also the on-disk sample representation.
#![no_std]
#![allow(non_snake_case)]

const MASK: i64 = 0xFFFFF;
const ERASE: i32 = 1;
const END: i32 = 2;

#[no_mangle]
pub extern "system" fn Java_mx_punto_Ink_sample(
    _env: *mut u8, _class: *mut u8, prev: i64,
    x16: i32, y16: i32, pressure: i32, flags: i32,
) -> i64 {
    let mut x = x16.clamp(0, MASK as i32);
    let mut y = y16.clamp(0, MASK as i32);
    let p = pressure.clamp(0, 1024);
    // Fine needle. Keep the saved stroke close to the firmware's 200-unit nib.
    let mut width = 16 + ((p * (2048 - p) * 4) >> 20);
    let erasing = flags & ERASE != 0;
    if erasing { width = 8 * 66; }

    if prev != 0 {
        let dx = x - (prev & MASK) as i32;
        let dy = y - ((prev >> 20) & MASK) as i32;
        let movement = dx.abs().max(dy.abs());
        // Ignore stationary pressure fluctuations. Never interpolate into the
        // future or wait for another sample. Always keep the exact endpoint.
        if movement == 0 || (movement < 4 && flags & END == 0) { return prev; }
        if !erasing {
            let old_width = (prev >> 40) as i32;
            if flags & END != 0 && p == 0 {
                width = old_width;
            } else {
                width = (old_width + width + 1) / 2;
            }
            if flags & END == 0 && movement < 48 {
                x -= dx / 4;
                y -= dy / 4;
            }
        }
    }
    (x as i64) | ((y as i64) << 20) | ((width as i64) << 40)
}
