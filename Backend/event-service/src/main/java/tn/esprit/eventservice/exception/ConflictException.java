package tn.esprit.eventservice.exception;

/** Regle metier violee : evenement complet, utilisateur deja inscrit, capacite trop petite... (HTTP 409). */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
