package com.cover.launcher

import android.os.UserHandle

/** UserHandle.toString() có dạng "UserHandle{10}". */
fun userIdOf(u: UserHandle): Int =
    Regex("\\d+").find(u.toString())?.value?.toIntOrNull() ?: 0
