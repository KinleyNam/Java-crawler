package org.jcrawler.hashset;

public class HashSet{
    private final int HASH_SIZE= 100;
    private static class Node{
        String url;
        Node next;
    }
    private Node hashtab[]=new Node[HASH_SIZE];
    /*computes a hash index for the input */
    private int hash(String input){
        return (input.hashCode() & 0x7fffffff) % HASH_SIZE;//& 0x7fffffff ensures that has is positive
    }
    /*adds the new node to the chain */
    public void add(String url){
        int hashValue= hash(url);
        for(Node current= hashtab[hashValue]; current!=null; current=current.next){
            if(current.url.equals(url)) return;
        }
        Node node= new Node();
        node.url=url;
        node.next= hashtab[hashValue];
        hashtab[hashValue]= node;
    }
    /*checks for hash */
    public boolean contains(String url){
        int hashValue= hash(url);
        for(Node current= hashtab[hashValue]; current!=null; current=current.next){
            if(current.url.equals(url)){
                return true;
            }
        }
        return false;
    }
    
    public void clear(){
        hashtab= new Node[HASH_SIZE];
    }
}