#!/usr/bin/env -S PYTHONPATH=../../../tools/extract-utils python3
#
# SPDX-FileCopyrightText: 2024 The LineageOS Project
# SPDX-License-Identifier: Apache-2.0
#

from extract_utils.file import File
from extract_utils.fixups_blob import (
    blob_fixup,
    blob_fixups_user_type,
)
from extract_utils.fixups_lib import (
    lib_fixup_remove,
    lib_fixups,
    lib_fixups_user_type,
)
from extract_utils.main import (
    ExtractUtils,
    ExtractUtilsModule,
)

namespace_imports = [
    'device/sony/sphinx',
    'hardware/qcom-caf/sm8150',
    'hardware/qcom-caf/wlan',
    'hardware/sony',
    'vendor/qcom/opensource/commonsys/display',
    'vendor/qcom/opensource/commonsys-intf/display',
    'vendor/qcom/opensource/dataservices',
    'vendor/qcom/opensource/display',
]

def lib_fixup_vendor_suffix(lib: str, partition: str, *args, **kwargs):
    return f'{lib}_{partition}' if partition == 'vendor' else None

lib_fixups: lib_fixups_user_type = {
    **lib_fixups,
    (
        'com.qualcomm.qti.dpm.api@1.0',
        'com.qualcomm.qti.imscmservice@1.0',
        'com.qualcomm.qti.imscmservice@2.0',
        'com.qualcomm.qti.imscmservice@2.1',
        'com.qualcomm.qti.imscmservice@2.2',
        'com.qualcomm.qti.uceservice@2.0',
        'com.qualcomm.qti.uceservice@2.1',
        'com.qualcomm.qti.uceservice@2.2',
        'vendor.qti.hardware.data.cne.internal.api@1.0',
        'vendor.qti.hardware.data.cne.internal.constants@1.0',
        'vendor.qti.hardware.data.cne.internal.server@1.0',
        'vendor.qti.hardware.data.connection@1.0',
        'vendor.qti.hardware.data.connection@1.1',
        'vendor.qti.hardware.data.dynamicdds@1.0',
        'vendor.qti.hardware.data.iwlan@1.0',
        'vendor.qti.hardware.data.qmi@1.0',
        'vendor.qti.hardware.tui_comm@1.0',
        'vendor.qti.ims.callinfo@1.0',
        'vendor.qti.ims.rcsconfig@1.0',
        'vendor.qti.ims.rcsconfig@1.1',
        'vendor.qti.imsrtpservice@3.0',
        'vendor.somc.hardware.miscta@1.0',
        'libmmosal',
    ): lib_fixup_vendor_suffix,
}

blob_fixups: blob_fixups_user_type = {
    (
        'vendor/bin/hw/vendor.semc.hardware.charger@1.0-service',
        'vendor/lib/com.qualcomm.qti.ant@1.0.so',
        'vendor/lib64/com.qualcomm.qti.ant@1.0.so',
        'vendor/lib/vendor.nxp.eventprocessor@1.0.so',
        'vendor/lib64/vendor.nxp.eventprocessor@1.0.so',
    ): blob_fixup()
        .replace_needed('libhidlbase.so', 'libhidlbase-v32.so'),
    (
        'vendor/etc/public.libraries.txt'
    ): blob_fixup()
        .regex_replace('libqti-perfd-client.so\n', ''),
    'vendor/etc/init/vendor.semc.hardware.charger@1.0-service.rc': blob_fixup()
        .regex_replace('user vendor', 'user system')
        .regex_replace('group vendor', 'group system'),
    'system/lib64/lib-imsvideocodec.so': blob_fixup()
        .add_needed('libgui_shim.so'),
	(
        'vendor/lib64/libdpps.so',
    ): blob_fixup()
        .replace_needed('libtinyxml2.so', 'libtinyxml2-v34.so'),
    'vendor/bin/hw/vendor.semc.hardware.secd@1.0-service': blob_fixup()
        .replace_needed('libcrypto.so', 'libcrypto-v33.so'),
    'vendor/lib/libsomc_alfortlpserv.so': blob_fixup()
        .add_needed('liblog.so'),
    'vendor/lib/libmorpho_dual_camera.so': blob_fixup()
        .add_needed('libutils.so'),
    'vendor/lib/libcammw.so': blob_fixup()
        .replace_needed('android.hardware.light-V1-ndk_platform.so', 'android.hardware.light-V1-ndk.so'),
    (
        'vendor/lib/vendor.semc.hardware.extlight-V1-ndk_platform.so',
        'vendor/lib64/vendor.semc.hardware.extlight-V1-ndk_platform.so',
        'vendor/bin/hw/vendor.semc.hardware.extlight-service.somc',
    ): blob_fixup()
        .replace_needed('android.hardware.light-V1-ndk_platform.so', 'android.hardware.light-V1-ndk.so'),
    'product/lib64/libdpmframework.so': blob_fixup()
        .replace_needed('libhidltransport.so', 'libcutils-v29.so'),
    'system/lib64/lib-imsvideocodec.so': blob_fixup()
        .add_needed('libgui_shim.so'),
	(
        'vendor/lib64/libdpps.so',
    ): blob_fixup()
        .replace_needed('libtinyxml2.so', 'libtinyxml2-v34.so'),
    (
        'vendor/lib/libsomc_camerahal.so',
        'vendor/lib/libsomc_chokoballpal.so',
    ): blob_fixup()
        .replace_needed('libui.so', 'libui-v34.so'),
    'vendor/lib64/sensors.ssc.so': blob_fixup()
        .binary_regex_replace(
            b'\xe8\x2b\x40\xb9\x1f\x0d\x00\x71\x81\x03\x00\x54',
            b'\xe8\x2b\x40\xb9\x1f\x0d\x00\x71\x1f\x20\x03\xd5',
        )
        .binary_regex_replace(
            b'\xe8\x23\x40\xb9\x1f\x0d\x00\x71\xe1\x01\x00\x54',
            b'\xe8\x23\x40\xb9\x1f\x0d\x00\x71\x1f\x20\x03\xd5',
        ),
    'vendor/etc/sensors/hals.conf': blob_fixup()
        .regex_replace('libhalsensor.adux1050.somc.so\n', ''),
    (
        'vendor/bin/hw/illumination_service',
        'vendor/lib/hw/lights.default.so',
        'vendor/lib64/hw/lights.default.so',
    ): blob_fixup()
        .remove_needed('android.hardware.light@2.0.so'),
}

module = ExtractUtilsModule(
    'sphinx',
    'sony',
    blob_fixups=blob_fixups,
    lib_fixups=lib_fixups,
    namespace_imports=namespace_imports,
)

if __name__ == '__main__':
    utils = ExtractUtils.device(module)
    utils.run()