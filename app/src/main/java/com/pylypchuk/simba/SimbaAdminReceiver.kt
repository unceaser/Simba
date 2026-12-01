package com.pylypchuk.simba

import android.app.admin.DeviceAdminReceiver

/**
 * Приймач адміністратора пристрою. Simba просить лише політику force-lock —
 * щоб таймер сну міг заблокувати телефон. Більше нічого.
 */
class SimbaAdminReceiver : DeviceAdminReceiver()
