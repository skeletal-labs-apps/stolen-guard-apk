# Recovery visibility, contacts, and volume

## Trigger source

Any sender may activate recovery with the exact `STOLEN ####` command when the four digits match the locally stored trigger-code hash. Trusted recovery contacts are informational and do not restrict or bypass the trigger code.

## Finder contact card

Protection setup collects the owner's name and phone number plus two named alternative contacts. These values are stored locally because they must remain readable without internet access. During active recovery, the full-screen lock-screen activity displays all three numbers above the stop-PIN form. If setup is incomplete, the contact card is hidden rather than showing partial or misleading information.

## Alarm resistance

While recovery is active, the foreground service reasserts maximum alarm-stream volume every 200 ms. The recovery activity consumes volume-up, volume-down, and mute keys and reasserts maximum alarm volume whenever it regains focus. The prior alarm volume is restored after authenticated recovery stop.

This is strong resistance, not an absolute hardware guarantee. Android system UI, shutdown, safe mode, manufacturer firmware, or physical damage remain outside a normal application's control.

## Connectivity limitation

Android does not allow an ordinary application to silently enable mobile data. Android 10 and newer also prevent ordinary applications from silently enabling Wi-Fi. Stolen Guard must not claim those actions. The siren, vibration, torch, lock-screen recovery UI, SMS trigger, and saved contact card remain local and do not require data connectivity.

This build remains **Internal Test Only**.
