package fr.toilettesparis;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/**
 * Toilettes publiques de Paris — wrapper WebView minimal.
 *
 * Une seule Activity plateforme (android.app.Activity, pas d'AndroidX),
 * une WebView qui charge l'application web locale depuis les assets.
 * Aucun réseau n'est requis au démarrage ; la permission INTERNET ne sert
 * qu'au bouton « ↻ ACTUALISER » (opendata.paris.fr).
 *
 * Géolocalisation : le bouton « ◎ ME LOCALISER » de la page appelle le pont
 * Java « AndroidLocation.locate() ». La permission POSITION n'est demandée
 * qu'à ce moment-là. La position obtenue est transmise à la page via
 * window.setUserPosition(lat, lon) ; c'est la page qui décide si elle est
 * dans Paris et l'affiche. En cas d'échec : window.setUserPositionError(kind).
 */
public class MainActivity extends Activity {

    private static final int REQ_LOCATION = 42;
    private static final long LOC_TIMEOUT_MS = 20000;
    /** Une position en cache de moins de 2 minutes est réutilisée telle quelle. */
    private static final long LAST_KNOWN_MAX_AGE_MS = 120000;

    private WebView webView;
    private LocationManager locationManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean locating = false;
    private LocationListener pendingListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        // Honore la balise <meta viewport> : la page est rendue à l'échelle
        // réelle de l'écran (pas de zoom arrière qui rendrait tout petit).
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        // Permet à la page locale file:// d'appeler opendata.paris.fr
        // (bouton « Actualiser »). Contenu local de confiance uniquement.
        s.setAllowFileAccessFromFileURLs(true);
        s.setAllowUniversalAccessFromFileURLs(true);

        // Garde toute la navigation dans la WebView.
        webView.setWebViewClient(new WebViewClient());

        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        // Pont JS pour le bouton « ◎ ME LOCALISER ». Exposé uniquement à la
        // page embarquée (contenu local de confiance, pas de navigation
        // externe : le WebViewClient ci-dessus bloque toute redirection).
        webView.addJavascriptInterface(new GeoBridge(), "AndroidLocation");

        webView.loadUrl("file:///android_asset/www/index.html");
        setContentView(webView);
    }

    /** Pont exposé à la page : window.AndroidLocation.locate(). */
    private class GeoBridge {
        @JavascriptInterface
        public void locate() {
            // Les méthodes @JavascriptInterface sont invoquées sur un thread
            // d'arrière-plan : on repasse sur le thread principal pour les
            // permissions et la localisation.
            handler.post(new Runnable() {
                @Override
                public void run() {
                    startLocate();
                }
            });
        }
    }

    private void startLocate() {
        if (locating) return;
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            // Première utilisation : on demande la permission à l'utilisateur.
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
            return;
        }
        fetchLocation();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_LOCATION) return;
        boolean granted = false;
        for (int r : grantResults) {
            if (r == PackageManager.PERMISSION_GRANTED) granted = true;
        }
        if (granted) {
            fetchLocation();
        } else {
            notifyError("permission");
        }
    }

    private void fetchLocation() {
        locating = true;
        try {
            // 1) Une position récente en cache suffit (immédiat, économe).
            Location best = null;
            String[] providers = {
                    LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER};
            for (String p : providers) {
                Location l = locationManager.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) {
                    best = l;
                }
            }
            if (best != null
                    && System.currentTimeMillis() - best.getTime() < LAST_KNOWN_MAX_AGE_MS) {
                deliver(best);
                return;
            }

            // 2) Sinon on demande une position fraîche (GPS + réseau).
            if (!locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    && !locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locating = false;
                notifyError("indisponible");
                return;
            }
            pendingListener = new LocationListener() {
                @Override
                public void onLocationChanged(Location location) {
                    deliver(location);
                }
                @Override
                public void onStatusChanged(String provider, int status, Bundle extras) {
                }
                @Override
                public void onProviderEnabled(String provider) {
                }
                @Override
                public void onProviderDisabled(String provider) {
                }
            };
            try {
                // null = Looper du thread appelant (thread principal).
                locationManager.requestSingleUpdate(
                        LocationManager.GPS_PROVIDER, pendingListener, null);
            } catch (Exception e) {
                // Provider absent ou désactivé : on tente le suivant.
            }
            try {
                locationManager.requestSingleUpdate(
                        LocationManager.NETWORK_PROVIDER, pendingListener, null);
            } catch (Exception e) {
                // Idem.
            }
            // Filet de sécurité : pas de position dans les 20 s → erreur.
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (locating) {
                        locating = false;
                        removePendingUpdates();
                        notifyError("timeout");
                    }
                }
            }, LOC_TIMEOUT_MS);
        } catch (SecurityException e) {
            locating = false;
            notifyError("permission");
        }
    }

    /** Envoie la position à la page (thread principal requis). */
    private void deliver(final Location location) {
        if (!locating) return;
        locating = false;
        removePendingUpdates();
        if (webView == null) return;
        final String js = "window.setUserPosition("
                + location.getLatitude() + "," + location.getLongitude() + ")";
        webView.post(new Runnable() {
            @Override
            public void run() {
                if (webView != null) webView.evaluateJavascript(js, null);
            }
        });
    }

    /** Envoie un code d'erreur à la page (« permission », « indisponible »…). */
    private void notifyError(final String kind) {
        locating = false;
        if (webView == null) return;
        webView.post(new Runnable() {
            @Override
            public void run() {
                if (webView != null) {
                    webView.evaluateJavascript(
                            "window.setUserPositionError('" + kind + "')", null);
                }
            }
        });
    }

    private void removePendingUpdates() {
        if (pendingListener != null) {
            try {
                locationManager.removeUpdates(pendingListener);
            } catch (Exception e) {
                // Déjà retiré ou provider mort : sans conséquence.
            }
            pendingListener = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        locating = false;
        handler.removeCallbacksAndMessages(null);
        removePendingUpdates();
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
