//! Which cores to run on. tinyasr splits its work into steps that wait for the slowest thread, so it runs fastest on
//! the big cores alone.

/// Pins the calling thread to the big cores (tinyasr's own threads inherit this). Returns how many there are, or 0 if
/// unknown, in which case nothing is pinned.
#[cfg(target_os = "android")]
pub fn pin_to_big_cores() -> usize {
    let capacity: Vec<u32> = (0..libc::CPU_SETSIZE as usize)
        .map_while(|n| std::fs::read_to_string(format!("/sys/devices/system/cpu/cpu{n}/cpu_capacity")).ok())
        .map(|s| s.trim().parse().unwrap_or(0))
        .collect();
    let max = capacity.iter().copied().max().unwrap_or(0);
    if max == 0 {
        return 0;
    }
    // SAFETY: a zeroed cpu_set_t is an empty set, and every index is below CPU_SETSIZE.
    unsafe {
        let mut set: libc::cpu_set_t = std::mem::zeroed();
        let mut big = 0;
        for (n, &c) in capacity.iter().enumerate() {
            if c * 10 >= max * 9 {
                libc::CPU_SET(n, &mut set);
                big += 1;
            }
        }
        if libc::sched_setaffinity(0, size_of::<libc::cpu_set_t>(), &set) == 0 { big } else { 0 }
    }
}

#[cfg(not(target_os = "android"))]
pub fn pin_to_big_cores() -> usize {
    0
}

/// Cores without the dot-product instructions run the int4 models several times slower.
pub fn is_slow() -> bool {
    #[cfg(target_arch = "aarch64")]
    return !std::arch::is_aarch64_feature_detected!("dotprod");
    #[cfg(not(target_arch = "aarch64"))]
    return cfg!(target_arch = "arm");
}
