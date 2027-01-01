package com.bankati.reconciliation.config;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Exécuteur de la réconciliation. Le contrat exige que la comparaison soit lancée APRÈS la réception du fichier,
 * en arrière-plan : le switch reçoit sa réponse 202 sans attendre. Dans les tests (async=false) on exécute
 * sur le même thread pour pouvoir vérifier le résultat tout de suite.
 */
@Configuration
public class AsyncConfig {

    @Bean(destroyMethod = "")
    public Executor reconciliationExecutor(ReconciliationProperties properties) {
        if (!properties.batch().async()) {
            return Runnable::run;
        }
        // Un seul thread : un lot à la fois, sans charger l'émetteur de lectures simultanées.
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "reconciliation-batch");
            t.setDaemon(true);
            return t;
        });
    }
}
